import Toybox.Lang;
import Toybox.Math;

// 6-hour weather outlook. Must match tools/forecast_ref.py for every case in
// tools/forecast_vectors.json (see source-debug/ForecastVectorTests.mc).
// Units: degC, hPa, m/s, km, hours; cloud 0..1; precipitation rate mm/h.
module VigilForecast {

    const P_MIN = 950.0d;
    const P_MAX = 1050.0d;
    const B_REF = 0.09d;
    const ONSET_THRESHOLD = 0.30d;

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

    function windTerm(theta as Double, v as Double, south as Boolean) as Double {
        if (theta < 0.0d || v < 0.5d) {
            return 0.0d;
        }
        var w = [5.2d, 3.2d, -1.1d, -5.2d, -11.5d, -7.3d, -3.2d, 0.9d];
        var th = theta;
        if (south) {
            th += 180.0d;
        }
        var turns = Math.floor(th / 360.0d).toNumber();
        th = th - 360.0d * turns + 22.5d;
        if (th >= 360.0d) {
            th -= 360.0d;
        }
        var idx = Math.floor(th / 45.0d).toNumber();
        if (idx < 0) {
            idx = 0;
        }
        if (idx > 7) {
            idx = 7;
        }
        return w[idx] as Double;
    }

    function outlookLevel(p as Double, r as Double, cloud as Double, w as Double, summer as Boolean) as Number {
        var s = 0.0d;
        if (summer) {
            if (r >= 0.1d) {
                s = 3.2d;
            } else if (r <= -0.1d) {
                s = -3.2d;
            }
        }
        var pz = 950.0d + 100.0d * (p - P_MIN) / (P_MAX - P_MIN) + w + s;
        var z = 0;
        var lvl = 0;
        if (r >= 0.1d) {
            z = rnd(0.1740d * (1031.40d - pz));
            lvl = (z <= 4) ? 0 : (z <= 7) ? 1 : (z <= 10) ? 2 : (z <= 12) ? 3 : 4;
        } else if (r <= -0.1d) {
            z = rnd(0.1553d * (1029.95d - pz));
            lvl = (z <= 1) ? 0 : (z <= 3) ? 1 : (z == 4) ? 2 : (z == 5) ? 3 : 4;
        } else {
            z = rnd(0.2314d * (1030.81d - pz));
            lvl = (z <= 3) ? 0 : (z <= 7) ? 1 : (z <= 10) ? 2 : (z <= 12) ? 3 : 4;
        }
        if (cloud > 0.85d && r <= -0.1d && lvl < 4) {
            lvl += 1;
        }
        if (cloud < 0.25d && lvl > 0) {
            lvl -= 1;
        }
        return lvl;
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
    // Returns { "text", "L" (6 levels), "onset" (0 = none), "p", "R" }
    function compute(inp as Dictionary) as Dictionary {
        var t = num(inp, "T", 0.0d);
        var td = num(inp, "Td", t);
        var v = num(inp, "V", 0.0d);
        var theta = num(inp, "theta", -1.0d);
        var c = num(inp, "C", 0.5d);
        var rNow = num(inp, "r", 0.0d);
        var c24 = num(inp, "C24", c);
        var thRaw = inp["Th"] as Array;
        var b = clampD(num(inp, "b", B_REF), 0.01d, 0.9d);
        var dark = flag(inp, "dark");
        var south = flag(inp, "south");
        var month = num(inp, "month", 1.0d).toNumber();
        var summer = south ? (month >= 10 || month <= 3) : (month >= 4 && month <= 9);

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

        // 1-3, 6. Hourly pressure, sky, outlook level, chance
        var w = windTerm(theta, v, south);
        var cH = new [7];
        var lvl = new [7];
        var pop = new [7];
        var cum = new [7];
        cH[0] = clampD(c, 0.0d, 1.0d);
        lvl[0] = 0;
        pop[0] = 0.0d;
        cum[0] = 0.0d;
        var dry = 1.0d;
        var qv = [0.05d, 0.12d, 0.19d, 0.29d, 0.49d];
        for (var h = 1; h < 7; h++) {
            var decay = expD(-h / 5.0d);
            var ph = p + 5.0d * rate * (1.0d - decay);
            var rh = rate * decay;
            cH[h] = clampD(c - 0.1d * rate * h, 0.0d, 1.0d);
            lvl[h] = outlookLevel(ph, rh, cH[h] as Double, w, summer);
            pop[h] = sigmoid(logit(qv[lvl[h] as Number] as Double) + logit(b) - logit(B_REF));
            dry = dry * Math.pow(1.0d - (pop[h] as Double), 1.0d / 6.0d).toDouble();
            cum[h] = 1.0d - dry;
        }

        var onset = 0;
        if (rNow <= 0.0d) {
            for (var h = 1; h < 7; h++) {
                if ((cum[h] as Double) >= ONSET_THRESHOLD) {
                    onset = h;
                    break;
                }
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
                for (var h = 3; h < 7; h++) {
                    if ((lvl[h] as Number) <= 1 && rate >= 0.1d) {
                        text = (typ[0] as String) + " ENDING " + hrs(h);
                        break;
                    }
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
            var pp = pop[onset] as Double;
            var sev2 = "LIGHT";
            if (rate <= -1.0d || pp >= 0.70d) {
                sev2 = "HEAVY";
            } else if (rate <= -0.5d || pp >= 0.50d) {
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
            "L" => [lvl[1], lvl[2], lvl[3], lvl[4], lvl[5], lvl[6]],
            "onset" => onset,
            "p" => p,
            "R" => rate
        };
    }
}
