import Toybox.Lang;
import Toybox.Math;

// 6-hour weather outlook. Must match tools/forecast_ref.py for every case in
// tools/forecast_vectors.json (see source-debug/ForecastVectorTests.mc).
// Units: degC, hPa, m/s, km, hours; cloud 0..1; precipitation rate mm/h.
module VigilForecast {

    const B_REF = 0.09d;

    // Chance of precipitation in the next 6 hours: one logistic formula, trained on dry
    // hours at 30 places worldwide and checked on 12 other places. It has no location,
    // wind-direction or calendar terms.
    const POP_INTERCEPT = -2.3492d;
    const POP_P_SL = -0.0469d;      // sea-level pressure - 1013.25 hPa
    const POP_DP3 = 0.0549d;        // pressure change over 3 h, hPa
    const POP_T = 0.0334d;          // temperature, degC
    const POP_SPREAD = -0.1008d;    // temperature - dew point
    const POP_DT24 = 0.0210d;       // temperature - temperature 24 h ago
    const POP_CLOUD = 1.4676d;      // cloud cover 0..1
    const POP_CLOUD24 = 0.2173d;    // cloud cover 24 h ago
    const POP_WIND = -0.0884d;      // wind, m/s
    const POP_GUST = 0.0723d;       // gust, m/s
    const POP_DAY = 0.6075d;        // 1 in daylight
    const POP_LOGIT_B = 0.4320d;    // logit of the local wet share
    const ONSET_THRESHOLD = 0.24d;  // predict precipitation at or above this chance
    const ONSET_SOON = 0.65d;       // at or above this chance it usually starts within ~2 h

    function num(inp as Dictionary, key as String, fallback as Double) as Double {
        var v = inp[key];
        if (v instanceof Double) {
            return v as Double;
        }
        if (v instanceof Float) {
            return (v as Float).toDouble();
        }
        if (v instanceof Number) {
            return (v as Number).toDouble();
        }
        if (v instanceof Long) {
            return (v as Long).toDouble();
        }
        return fallback;
    }

    function flag(inp as Dictionary, key as String) as Boolean {
        var v = inp[key];
        if (v instanceof Boolean) {
            return v as Boolean;
        }
        return num(inp, key, 0.0d) != 0.0d;
    }

    function rnd(x as Double) as Number {
        if (x >= 0.0d) {
            return Math.floor(x + 0.5d).toNumber();
        }
        return -(Math.floor(-x + 0.5d).toNumber());
    }

    function clampD(x as Double, lo as Double, hi as Double) as Double {
        if (x < lo) {
            return lo;
        }
        if (x > hi) {
            return hi;
        }
        return x;
    }

    function expD(x as Double) as Double {
        return Math.pow(2.718281828459045d, x).toDouble();
    }

    function logit(x as Double) as Double {
        return Math.ln(x / (1.0d - x)).toDouble();
    }

    function sigmoid(x as Double) as Double {
        return 1.0d / (1.0d + expD(-x));
    }

    function seaLevel(ps as Double, z as Double, t as Double) as Double {
        var base = 1.0d - 0.0065d * z / (t + 0.0065d * z + 273.15d);
        return ps * Math.pow(base, -5.257d).toDouble();
    }

    function precipChance(p as Double, dp3 as Double, t as Double, td as Double, t24 as Double,
                          cloud as Double, cloud24 as Double, wind as Double, gust as Double,
                          dark as Boolean, b as Double) as Double {
        var x = POP_INTERCEPT + POP_P_SL * (p - 1013.25d) + POP_DP3 * dp3 + POP_T * t
            + POP_SPREAD * (t - td) + POP_DT24 * (t - t24) + POP_CLOUD * cloud
            + POP_CLOUD24 * cloud24 + POP_WIND * wind + POP_GUST * gust
            + (dark ? 0.0d : POP_DAY) + POP_LOGIT_B * logit(b);
        return sigmoid(x);
    }

    // Type from wet-bulb temperature, refined by the API's WMO weather code when the
    // surface values cannot tell (freezing rain, hail, drizzle). code -1 = unknown.
    function precipType(tw as Double, code as Number) as String {
        var base = (tw <= 0.5d) ? "SNOW" : (tw <= 2.0d) ? "SLEET" : "RAIN";
        if (code == 96 || code == 99) {
            return "HAIL";
        }
        if (code == 66 || code == 67) {
            return "FREEZING RAIN";
        }
        if (code == 56 || code == 57) {
            return "FREEZING DRIZZLE";
        }
        if ((code == 51 || code == 53 || code == 55) && base.equals("RAIN")) {
            return "DRIZZLE";
        }
        return base;
    }

    function withSeverity(sev as String, typ as String) as String {
        if (typ.equals("RAIN") || typ.equals("SNOW") || typ.equals("SLEET")) {
            return sev + " " + typ;
        }
        return typ;
    }

    function isHail(code as Number) as Boolean {
        return code == 96 || code == 99;
    }

    function skyCat(c as Double) as Number {
        if (c < 0.25d) {
            return 0;
        }
        if (c <= 0.6d) {
            return 1;
        }
        return 2;
    }

    function hrs(n as Number) as String {
        if (n == 1) {
            return "IN 1HR";
        }
        return "IN " + n.toString() + "HRS";
    }

    // inp keys: T Td V theta(-1 = calm) C r C24 Th(7 values) b dark south month
    //           ps ps3 z z3 ltD(-1 = none) ltV
    //           optional: wc (WMO codes now..+6h) gust (m/s) imp (imperial units)
    // Returns { "text", "lines", "p6" (6 h chance), "onset" (0 = none), "p", "R" }
    function compute(inp as Dictionary) as Dictionary {
        var t = num(inp, "T", 0.0d);
        var td = num(inp, "Td", t);
        var v = num(inp, "V", 0.0d);
        var c = num(inp, "C", 0.5d);
        var rNow = num(inp, "r", 0.0d);
        var c24 = num(inp, "C24", c);
        var thRaw = inp["Th"] as Array;
        var b = clampD(num(inp, "b", B_REF), 0.01d, 0.9d);
        var dark = flag(inp, "dark");

        var th = new [7];
        for (var i = 0; i < 7; i++) {
            var raw = thRaw[i];
            if (raw instanceof Double) {
                th[i] = raw as Double;
            } else if (raw instanceof Float) {
                th[i] = (raw as Float).toDouble();
            } else if (raw instanceof Number) {
                th[i] = (raw as Number).toDouble();
            } else {
                th[i] = t;
            }
        }

        // 1. Pressure
        var p = seaLevel(num(inp, "ps", 1013.25d), num(inp, "z", 0.0d), t);
        var p3 = seaLevel(num(inp, "ps3", 1013.25d), num(inp, "z3", 0.0d), t);
        var rate = (p - p3) / 3.0d;

        // 4-5. Temperature, dew point, wet bulb, type (index 0 = now)
        var k = clampD((1.0d - 0.6d * c) / (1.0d - 0.6d * c24), 0.5d, 2.0d);
        var wc = new [7];
        var wcRaw = inp["wc"];
        for (var i = 0; i < 7; i++) {
            wc[i] = -1;
            if (wcRaw instanceof Array && i < (wcRaw as Array).size()) {
                var cv = (wcRaw as Array)[i];
                if (cv instanceof Number) {
                    wc[i] = cv as Number;
                } else if (cv instanceof Double) {
                    wc[i] = (cv as Double).toNumber();
                } else if (cv instanceof Float) {
                    wc[i] = (cv as Float).toNumber();
                }
            }
        }
        var gust = num(inp, "gust", v);
        var imperial = flag(inp, "imp");

        var tH = new [7];
        var spread = new [7];
        var typ = new [7];
        var twH = new [7];
        for (var h = 0; h < 7; h++) {
            var tt = t;
            if (h > 0) {
                tt = t + 0.7d * k * ((th[h] as Double) - (th[0] as Double));
            }
            var tdh = (td < tt) ? td : tt;
            tH[h] = tt;
            spread[h] = tt - tdh;
            twH[h] = tt - (tt - tdh) / 3.0d;
            typ[h] = precipType(twH[h] as Double, wc[h] as Number);
        }
        if (rNow > 0.0d && rNow < 0.5d && (typ[0] as String).equals("RAIN")) {
            for (var h = 0; h < 7; h++) {
                if ((typ[h] as String).equals("RAIN")) {
                    typ[h] = "DRIZZLE";
                }
            }
        }

        // 2-3. Chance of precipitation in the next 6 h, and when it is likely to start.
        // The chance says little about timing: in testing, onsets clustered 2-3 h out.
        var p6 = precipChance(p, p - p3, t, (td < t) ? td : t, th[0] as Double,
            clampD(c, 0.0d, 1.0d), clampD(c24, 0.0d, 1.0d), v, gust, dark, b);
        var onset = 0;
        if (rNow <= 0.0d && p6 >= ONSET_THRESHOLD) {
            onset = (p6 >= ONSET_SOON) ? 2 : 3;
        }

        // 6. Sky: the phone's hourly cloud forecast (cc: this hour .. +6 h, 0..1), averaged
        // over neighbouring hours so a one-hour dip in the model does not flip the category.
        // Without it the sky is assumed unchanged (pressure alone predicted sky badly).
        var cH = new [7];
        var cNow = clampD(c, 0.0d, 1.0d);
        var ccRaw = inp["cc"];
        var ccN = (ccRaw instanceof Array) ? (ccRaw as Array).size() : 0;
        if (ccN > 0) {
            var cc = new [ccN];
            for (var j = 0; j < ccN; j++) {
                var cv2 = (ccRaw as Array)[j];
                var cd = cNow;
                if (cv2 instanceof Double) {
                    cd = cv2 as Double;
                } else if (cv2 instanceof Float) {
                    cd = (cv2 as Float).toDouble();
                } else if (cv2 instanceof Number) {
                    cd = (cv2 as Number).toDouble();
                }
                cc[j] = clampD(cd, 0.0d, 1.0d);
            }
            var sum0 = cNow;
            var n0 = 1;
            for (var j = 0; j < 3 && j < ccN; j++) {
                sum0 += cc[j] as Double;
                n0 += 1;
            }
            cH[0] = sum0 / n0;
            for (var h = 1; h < 7; h++) {
                var sumH = 0.0d;
                var nH = 0;
                for (var j = h - 1; j <= h + 1 && j < ccN; j++) {
                    sumH += cc[j] as Double;
                    nH += 1;
                }
                cH[h] = (nH > 0) ? sumH / nH : (cH[h - 1] as Double);
            }
        } else {
            for (var h = 0; h < 7; h++) {
                cH[h] = cNow;
            }
        }

        var calmDark = dark && v < 2.0d;
        var absRate3 = 3.0d * rate;
        if (absRate3 < 0.0d) {
            absRate3 = -absRate3;
        }
        var windUp = absRate3 >= 3.0d;

        // 7. Thunderstorm: -1 none, 0 now, else hours until arrival
        var d = num(inp, "ltD", -1.0d);
        var lv = num(inp, "ltV", 0.0d);
        var storm = -1;
        if (d >= 0.0d) {
            if (d <= 16.0d) {
                storm = 0;
            } else if (lv > 0.0d && d / lv <= 6.0d) {
                storm = Math.ceil(d / lv).toNumber();
                if (storm < 1) {
                    storm = 1;
                }
            }
        }

        var snowMm = 0.0d;
        if (rNow > 0.0d && (typ[1] as String).equals("SNOW")) {
            var tw1 = twH[1] as Double;
            snowMm = 2.0d * rNow * ((tw1 > -2.0d) ? 8.0d : (tw1 >= -6.0d) ? 12.0d : 15.0d);
        }
        var hailH = 0;
        for (var h = 1; h < 7; h++) {
            if (isHail(wc[h] as Number)) {
                hailH = h;
                break;
            }
        }
        var freezeH = 0;
        if (t > 0.0d) {
            for (var h = 1; h < 7; h++) {
                if ((tH[h] as Double) <= 0.0d) {
                    freezeH = h;
                    break;
                }
            }
        }
        var windy = v >= 10.0d || gust >= 15.0d;

        // Message: change and impact only
        // Up to three lines, most urgent first; the watch cycles through them.
        var stormText = null;
        if (isHail(wc[0] as Number)) {
            stormText = "HAIL";
        } else if (storm == 0) {
            stormText = "THUNDERSTORM";
        } else if (hailH > 0) {
            stormText = "HAIL " + hrs(hailH);
        } else if (storm > 0) {
            stormText = "THUNDERSTORM " + hrs(storm);
        }
        var text = null;
        if (rNow > 0.0d) {
            var sev = "";
            if ((typ[0] as String).equals("SNOW")) {
                sev = (rNow < 1.0d) ? "LIGHT" : (rNow < 2.5d) ? "MODERATE" : "HEAVY";
            } else {
                sev = (rNow < 2.5d) ? "LIGHT" : (rNow < 7.6d) ? "MODERATE" : "HEAVY";
            }
            for (var h = 1; h < 7; h++) {
                if (!(typ[h] as String).equals(typ[0] as String)) {
                    text = withSeverity(sev, typ[h] as String) + " " + hrs(h);
                    break;
                }
            }
            if (text == null) {
                text = withSeverity(sev, typ[0] as String);
                if ((typ[0] as String).equals("SNOW")) {
                    var depth = imperial ? rnd(snowMm / 25.4d) : rnd(snowMm / 10.0d);
                    if (depth >= 1) {
                        text = text + " +" + depth.toString() + (imperial ? "IN" : "CM");
                    }
                }
            }
        } else if (onset > 0) {
            var sev2 = "LIGHT";
            if (rate <= -1.0d || p6 >= 0.70d) {
                sev2 = "HEAVY";
            } else if (rate <= -0.5d || p6 >= 0.50d) {
                sev2 = "MODERATE";
            }
            text = withSeverity(sev2, typ[onset] as String) + " " + hrs(onset);
        } else if (calmDark && (spread[0] as Double) < 1.0d) {
            text = "FOG";
        } else if (calmDark) {
            for (var h = 1; h < 7; h++) {
                if ((spread[h] as Double) < 1.0d) {
                    text = "FOG " + hrs(h);
                    break;
                }
            }
        }
        var lines = [];
        if (stormText != null) {
            lines.add(stormText);
        }
        if (text != null && (stormText == null || !(text as String).equals(stormText as String))) {
            lines.add(text);
        }
        if (freezeH > 0) {
            lines.add("FREEZING " + hrs(freezeH));
        }
        if (windUp) {
            lines.add("WIND INCREASING");
        } else if (windy) {
            lines.add("WINDY");
        }
        if (rNow <= 0.0d && onset == 0) {
            var nowCat = skyCat(cH[0] as Double);
            for (var h = 1; h < 7; h++) {
                var cat = skyCat(cH[h] as Double);
                if (cat == 2 && nowCat != 2) {
                    lines.add("CLOUDS " + hrs(h));
                    break;
                }
                if (cat == 0 && nowCat != 0) {
                    lines.add("CLEARING " + hrs(h));
                    break;
                }
            }
        }
        if (lines.size() == 0) {
            var c0 = cH[0] as Double;
            if (c0 < 0.25d) {
                lines.add(dark ? "CLEAR" : "CLEAR AND SUNNY");
            } else if (c0 <= 0.6d) {
                lines.add("PARTLY CLOUDY");
            } else {
                lines.add((c0 > 0.85d) ? "OVERCAST" : "CLOUDY");
            }
        }
        if (lines.size() > 3) {
            lines = lines.slice(0, 3);
        }

        return {
            "text" => lines[0],
            "lines" => lines,
            "p6" => p6,
            "onset" => onset,
            "p" => p,
            "R" => rate
        };
    }
}
