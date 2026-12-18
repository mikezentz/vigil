import Toybox.Activity;
import Toybox.ActivityMonitor;
import Toybox.Application.Properties;
import Toybox.Application.Storage;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.Position;
import Toybox.SensorHistory;
import Toybox.System;
import Toybox.Time;
import Toybox.Time.Gregorian;
import Toybox.WatchUi;
import Toybox.Weather;

class VigilWatchView extends WatchUi.WatchFace {

    private var _isSleeping as Boolean = false;
    private const STALE_SYNC_SEC = 3600;
    private var _fitCx as Number = 0;
    private var _fitCy as Number = 0;
    private var _fitRa as Number = 0;
    private var _fitRb as Number = 0;
    private var _fitCutoff as Number = 0;
    private var _baroTrendAt as Number = 0;
    private var _baroTrendHpa as Float? = null;
    private var _wfixAt as Number = 0;
    private var _wfix as Array? = null;
    private var _sunComputedAt as Number = 0;
    private var _sunEventAt as Number = 0;
    private var _sunLabel as String = "";
    private var _sunMoment as Time.Moment? = null;
    private var _baroSpanSec as Number = 0;
    private var _fcAt as Number = 0;
    private var _fcTs as Number = -1;
    private var _fcLines as Array? = null;

    function initialize() {
        WatchFace.initialize();
    }

    function onLayout(dc as Graphics.Dc) as Void {
    }

    function onShow() as Void {
    }

    function onHide() as Void {
    }

    function onEnterSleep() as Void {
        _isSleeping = true;
        WatchUi.requestUpdate();
    }

    function onExitSleep() as Void {
        _isSleeping = false;
        WatchUi.requestUpdate();
    }

    function onUpdate(dc as Graphics.Dc) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var cx = w / 2;
        var cy = h / 2;
        var isAmoledHiRes = (w >= 390);
        var deviceSettings = System.getDeviceSettings();
        var clockTime = System.getClockTime();

        var arcR = (w / 2) - (isAmoledHiRes ? 15 : 10);
        var pen = isAmoledHiRes ? 9 : 6;
        _fitCx = cx;
        _fitCy = cy;
        _fitRa = (arcR - (pen / 2.0) - 4).toNumber();
        _fitRb = ((w / 2) - 2) - (isAmoledHiRes ? 8 : 5) - 3;
        _fitCutoff = (arcR * 0.7071 + (pen / 2.0) + 2).toNumber();

        var vigil = loadVigilData();
        var score = getInt(vigil, "score", 0);
        var rank = getInt(vigil, "rank", 0);
        var bleCount = getInt(vigil, "ble", 0);
        var threatColor = threatColorForRank(rank, bleCount > 0);

        // Fenix 8 AMOLED Always-On Display (AOD) burn-in safe mode
        if (_isSleeping && deviceSettings.requiresBurnInProtection) {
            drawAmoledAod(dc, w, h, cx, cy, clockTime, deviceSettings.is24Hour, score, threatColor);
            return;
        }

        // Full Tactical HUD Render (AMOLED active or Fenix 8 Solar MIP)
        dc.setColor(Graphics.COLOR_BLACK, Graphics.COLOR_BLACK);
        dc.clear();

        drawBezelTicks(dc, cx, cy, (w / 2) - 2, isAmoledHiRes);
        drawThreatArc(dc, cx, cy, arcR, pen, score, threatColor);

        // Top Sector & Threat Posture Badge
        var levelStr = getString(vigil, "lvl", "STANDBY");
        var sectorStr = watchSectorText(vigil);
        var badgeCands = (bleCount > 0)
            ? ["BLE TRACKER x" + bleCount.toString(), "TRACKER x" + bleCount.toString()]
            : [levelStr + " • " + score.toString(), levelStr + " " + score.toString()];
        drawRow(dc, (h * 0.15).toNumber(), Graphics.FONT_XTINY, threatColor, badgeCands);

        var sectorClean = stripGpsPrefix(sectorStr);
        var sectorCompacted = compactSector(sectorClean);
        drawRow(dc, (h * 0.23).toNumber(), Graphics.FONT_XTINY, 0x94A3B8, [
            sectorClean,
            sectorCompacted,
            trimDecimals(sectorCompacted, 5),
            trimDecimals(sectorCompacted, 4)
        ]);

        // Hero Digital Clock
        var timeStr = formatTime(clockTime, deviceSettings.is24Hour);
        var showSeconds = getBoolProp("showSeconds", true);
        var drawSecs = !_isSleeping && showSeconds;
        var timeCentreY = (h * 0.44).toNumber();
        var secCentreY = (h * 0.47).toNumber();
        var secFont = Graphics.FONT_XTINY;
        var secFh = dc.getFontHeight(secFont);
        var secW = dc.getTextWidthInPixels("00", secFont);
        var secGap = isAmoledHiRes ? 6 : 4;
        var timeFonts = [
            isAmoledHiRes ? Graphics.FONT_NUMBER_THAI_HOT : Graphics.FONT_NUMBER_HOT,
            Graphics.FONT_NUMBER_MEDIUM,
            Graphics.FONT_NUMBER_MILD
        ];
        var timeFont = timeFonts[timeFonts.size() - 1];
        var timeW = dc.getTextWidthInPixels(timeStr, timeFont);
        for (var i = 0; i < timeFonts.size(); i++) {
            var f = timeFonts[i];
            var fh = dc.getFontHeight(f);
            var wpx = dc.getTextWidthInPixels(timeStr, f);
            var fits = wpx <= availWidth(timeCentreY - (fh / 2), fh);
            if (fits && drawSecs) {
                fits = (wpx / 2 + secGap + secW) <= (availWidth(secCentreY - (secFh / 2), secFh) / 2);
            }
            if (fits) {
                timeFont = f;
                timeW = wpx;
                break;
            }
        }
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, timeCentreY, timeFont, timeStr, Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        // Seconds (only when awake)
        if (drawSecs) {
            var secStr = clockTime.sec.format("%02d");
            dc.setColor(threatColor, Graphics.COLOR_TRANSPARENT);
            dc.drawText(
                cx + (timeW / 2) + secGap,
                secCentreY,
                secFont,
                secStr,
                Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER
            );
        }

        // Date + Watch Battery + Live HR Row
        var nowInfo = Gregorian.info(Time.now(), Time.FORMAT_MEDIUM);
        var dateStr = nowInfo.day_of_week.toUpper() + " " + nowInfo.day.format("%02d") + " " + nowInfo.month.toUpper();
        var battPct = System.getSystemStats().battery.toNumber();
        var hrVal = readHeartRate();
        var statusCands = [
            dateStr + "  •  " + battPct.toString() + "%",
            dateStr + " • " + battPct.toString() + "%"
        ];
        if (hrVal != null) {
            statusCands = [
                dateStr + "  •  " + battPct.toString() + "%  •  " + hrVal.toString() + "bpm",
                dateStr + " • " + battPct.toString() + "% • " + hrVal.toString() + "bpm",
                dateStr + " • " + battPct.toString() + "% • " + hrVal.toString(),
                dateStr + " • " + battPct.toString() + "%"
            ];
        }
        drawRow(dc, (h * 0.557).toNumber(), Graphics.FONT_XTINY, 0xCBD5E1, statusCands);

        // Horizontal Tactical Divider
        dc.setColor(0x1E293B, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(1);
        var divY = (h * 0.643).toNumber();
        dc.drawLine((w * 0.19).toNumber(), divY, (w * 0.81).toNumber(), divY);

        // Live Vigil Environment Strip: Temp • Wind • AQI (with watch barometer fallback)
        var tempStr = getString(vigil, "temp", "--");
        var windStr = getString(vigil, "wind", "--");
        var aqiVal = getInt(vigil, "aqi", -1);
        var envCands = ["ENABLE VIGIL BRIDGE", "ENABLE BRIDGE"];
        if (vigil != null) {
            var aqiPart = "";
            if (aqiVal >= 0) {
                aqiPart = "AQI " + aqiVal.toString();
            } else {
                var wBaro = readWatchBarometerHpa();
                if (wBaro != null) {
                    aqiPart = (wBaro as Float).format("%.0f") + " hPa";
                } else {
                    aqiPart = getString(vigil, "pres", "--");
                }
            }
            envCands = [
                tempStr + "  •  " + windStr + "  •  " + aqiPart,
                tempStr + " • " + windStr + " • " + aqiPart,
                tempStr + "•" + windStr + "•" + aqiPart,
                tempStr + " • " + windStr
            ];
        } else {
            var localPres = readWatchBarometerHpa();
            if (localPres != null) {
                envCands = [
                    "BARO " + localPres.format("%.0f") + " hPa • SYNC PHONE",
                    "BARO " + localPres.format("%.0f") + " hPa"
                ];
            }
        }
        drawRow(dc, (h * 0.657).toNumber(), Graphics.FONT_XTINY, 0xF8FAFC, envCands);

        // Bottom Alert / Solar Ticker
        var topHazard = getString(vigil, "top", "");
        var sunLbl = getString(vigil, "sunLbl", "");
        var sunAt = getString(vigil, "sunAt", "");
        var sunIn = getString(vigil, "sunIn", "");
        refreshWatchSun(vigil);
        if (_sunMoment != null) {
            var sunInfo = Gregorian.info(_sunMoment as Time.Moment, Time.FORMAT_MEDIUM);
            sunLbl = _sunLabel;
            sunAt = (sunInfo.hour as Number).format("%02d") + ":" + (sunInfo.min as Number).format("%02d");
            var sunDiff = (_sunMoment as Time.Moment).value() - Time.now().value();
            if (sunDiff < 0) {
                sunDiff = 0;
            }
            var sunH = sunDiff / 3600;
            var sunM = (sunDiff % 3600) / 60;
            sunIn = (sunH > 0) ? sunH.toString() + "h " + sunM.toString() + "m" : sunM.toString() + "m";
        }
        var tickerCands = ["127.0.0.1:8765/vigil.json", "127.0.0.1:8765"];
        var tickerColor = 0x94A3B8;

        // Urgent nearby lightning strike overrides every other ticker state
        var ltM = getInt(vigil, "ltM", -1);
        var ltTs = getInt(vigil, "ltTs", 0);
        var ltAge = Time.now().value() - ltTs;
        if (ltAge < 0) {
            ltAge = 0;
        }
        var ltActive = ltM >= 0 && ltM <= 16093 && ltTs > 0 && ltAge <= 1800;
        if (ltActive) {
            var ltDist = "";
            if (deviceSettings.distanceUnits == System.UNIT_STATUTE) {
                ltDist = (ltM / 1609.344).format("%.1f") + "MI";
            } else {
                ltDist = (ltM / 1000.0).format("%.1f") + "KM";
            }
            var ltMin = ltAge / 60;
            var ltAgeStr = (ltMin == 0) ? "NOW" : ltMin.toString() + "M AGO";
            tickerCands = [
                "LIGHTNING " + ltDist + " • " + ltAgeStr,
                "LIGHTNING " + ltDist + " " + ltAgeStr,
                "LTNG " + ltDist + " " + ltAgeStr,
                "LTNG " + ltDist
            ];
            tickerColor = (ltM <= 8047) ? 0xEF4444 : 0xF59E0B;
        } else if (bleCount > 0) {
            tickerCands = ["SUSPECTED TRACKER NEARBY", "TRACKER NEARBY"];
            tickerColor = 0xEF4444;
        } else {
            // Rotating slots: [alert, outlook] while an alert is active, else [outlook, sun]
            var slotCands = [];
            var slotColors = [];
            var alertActive = score >= 45 && topHazard.length() > 0;
            if (alertActive) {
                slotCands.add([topHazard]);
                slotColors.add(threatColor);
            }
            var outlook = forecastLines(vigil);
            if (outlook != null) {
                var ols = outlook as Array;
                for (var oi = 0; oi < ols.size(); oi++) {
                    var ol = ols[oi] as String;
                    var full = ol.substring(0, 1) + ol.toLower().substring(1, ol.length());
                    var short1 = replaceFirst(full, "Moderate", "Mod");
                    short1 = replaceFirst(short1, "Thunderstorm", "T-storm");
                    short1 = replaceFirst(short1, "Freezing drizzle", "Frz drizzle");
                    slotCands.add([full, short1, replaceFirst(short1, " in ", " ")]);
                    slotColors.add(0xF8FAFC);
                }
            }
            if (!alertActive && sunLbl.length() > 0 && sunAt.length() > 0) {
                slotCands.add([
                    sunLbl + " " + sunAt + " (" + sunIn + ")",
                    sunLbl + " " + sunAt + " " + sunIn,
                    sunLbl + " " + sunAt + " " + stripSpaces(sunIn),
                    sunLbl + " " + sunAt
                ]);
                slotColors.add(0x38BDF8);
            }
            if (slotCands.size() > 0) {
                var rot = _isSleeping ? clockTime.min : (clockTime.min * 60 + clockTime.sec) / 5;
                var slot = rot % slotCands.size();
                tickerCands = slotCands[slot] as Array;
                tickerColor = slotColors[slot] as Number;
            } else if (topHazard.length() > 0) {
                tickerCands = [topHazard];
            }
        }
        drawRow(dc, (h * 0.736).toNumber(), Graphics.FONT_XTINY, tickerColor, tickerCands);

        // Elevation + Baro Trend Footer (sync status only when stale)
        var isStatuteElev = false;
        if (deviceSettings has :elevationUnits && deviceSettings.elevationUnits == System.UNIT_STATUTE) {
            isStatuteElev = true;
        }
        var footerStale = isSyncStale(vigil);
        var footerColor = footerStale ? 0xF59E0B : Graphics.COLOR_LT_GRAY;
        var footerCands = footerStale
            ? staleSyncCandidates(deviceSettings.phoneConnected, vigil)
            : sarFooterCandidates(isStatuteElev);
        drawRow(dc, (h * 0.814).toNumber(), Graphics.FONT_XTINY, footerColor, footerCands);
    }

    private function drawAmoledAod(
        dc as Graphics.Dc,
        w as Number,
        h as Number,
        cx as Number,
        cy as Number,
        clockTime as System.ClockTime,
        is24Hour as Boolean,
        score as Number,
        threatColor as Number
    ) as Void {
        dc.setColor(Graphics.COLOR_BLACK, Graphics.COLOR_BLACK);
        dc.clear();

        // Subtle minute-based pixel shift (-2..+2 px) for AMOLED burn-in compliance
        var shiftX = (clockTime.min % 5) - 2;
        var shiftY = ((clockTime.min / 5) % 5) - 2;

        // Minimal dim threat arc marker (low pixel count)
        dc.setColor(threatColor, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(3);
        dc.drawArc(cx + shiftX, cy + shiftY, (w / 2) - 14, Graphics.ARC_CLOCKWISE, 110, 70);

        // Dimmed clean time
        var timeStr = formatTime(clockTime, is24Hour);
        dc.setColor(0x94A3B8, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx + shiftX, (h * 0.46).toNumber() + shiftY, Graphics.FONT_NUMBER_MEDIUM, timeStr, Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        dc.setColor(0x475569, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx + shiftX, (h * 0.62).toNumber() + shiftY, Graphics.FONT_XTINY, "VIGIL " + score.toString(), Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function drawBezelTicks(
        dc as Graphics.Dc,
        cx as Number,
        cy as Number,
        outerR as Number,
        isHiRes as Boolean
    ) as Void {
        var majorLen = isHiRes ? 8 : 5;
        var minorLen = isHiRes ? 4 : 3;
        for (var i = 0; i < 60; i++) {
            var rad = (i * 6 - 90) * Math.PI / 180.0;
            var isMajor = (i % 5 == 0);
            var innerR = outerR - (isMajor ? majorLen : minorLen);
            dc.setColor(isMajor ? 0x475569 : 0x1E293B, Graphics.COLOR_TRANSPARENT);
            dc.setPenWidth(isMajor ? 2 : 1);
            var x1 = cx + (innerR * Math.cos(rad)).toNumber();
            var y1 = cy + (innerR * Math.sin(rad)).toNumber();
            var x2 = cx + (outerR * Math.cos(rad)).toNumber();
            var y2 = cy + (outerR * Math.sin(rad)).toNumber();
            dc.drawLine(x1, y1, x2, y2);
        }
    }

    private function drawThreatArc(
        dc as Graphics.Dc,
        cx as Number,
        cy as Number,
        radius as Number,
        penWidth as Number,
        score as Number,
        accentColor as Number
    ) as Void {
        // Connect IQ angles: 0° = 3 o'clock, counter-clockwise positive.
        // 225° (7:30) clockwise to 315° (4:30) sweeps 270° across the top.
        dc.setPenWidth(penWidth);
        dc.setColor(0x1E293B, Graphics.COLOR_TRANSPARENT);
        dc.drawArc(cx, cy, radius, Graphics.ARC_CLOCKWISE, 225, 315);

        var clamped = score;
        if (clamped < 4) {
            clamped = 4;
        } else if (clamped > 100) {
            clamped = 100;
        }
        var sweepDeg = (270.0 * clamped / 100.0).toNumber();
        var endAngle = (225 - sweepDeg + 360) % 360;
        dc.setColor(accentColor, Graphics.COLOR_TRANSPARENT);
        dc.drawArc(cx, cy, radius, Graphics.ARC_CLOCKWISE, 225, endAngle);
    }

    private function threatColorForRank(rank as Number, hasTrackerAlert as Boolean) as Number {
        if (hasTrackerAlert || rank >= 4) {
            return 0xEF4444; // Critical Red
        }
        if (rank == 3) {
            return 0xF97316; // High Orange
        }
        if (rank == 2) {
            return 0xF59E0B; // Moderate Amber
        }
        if (rank == 1) {
            return 0x38BDF8; // Advisory Cyan
        }
        return 0x22C55E; // Clear Emerald
    }

    private function formatTime(clockTime as System.ClockTime, is24Hour as Boolean) as String {
        var h = clockTime.hour;
        if (!is24Hour) {
            h = h % 12;
            if (h == 0) {
                h = 12;
            }
            return h.toString() + ":" + clockTime.min.format("%02d");
        }
        return h.format("%02d") + ":" + clockTime.min.format("%02d");
    }

    private function chordHalf(r as Number, d as Number) as Number {
        if (d >= r) {
            return 0;
        }
        return Math.sqrt(r * r - d * d).toNumber();
    }

    private function availWidth(yTop as Number, fontHeight as Number) as Number {
        var dTop = yTop - _fitCy;
        var dBot = yTop + fontHeight - _fitCy;
        var aTop = dTop < 0 ? -dTop : dTop;
        var aBot = dBot < 0 ? -dBot : dBot;
        var far = aTop > aBot ? aTop : aBot;
        var half = 0;
        if (dBot <= _fitCutoff) {
            half = chordHalf(_fitRa, far);
        } else {
            half = chordHalf(_fitRb, far);
            if (dTop < _fitCutoff) {
                var lim = chordHalf(_fitRa, _fitCutoff);
                if (lim < half) {
                    half = lim;
                }
            }
        }
        return (2 * half).toNumber();
    }

    private function fitText(dc as Graphics.Dc, font as Graphics.FontType, candidates as Array, maxW as Number) as String {
        var fallback = "";
        for (var i = 0; i < candidates.size(); i++) {
            var cand = candidates[i] as String;
            fallback = cand;
            if (dc.getTextWidthInPixels(cand, font) <= maxW) {
                return cand;
            }
        }
        var t = fallback;
        while (t.length() > 0) {
            t = t.substring(0, t.length() - 1);
            if (dc.getTextWidthInPixels(t + "…", font) <= maxW) {
                return t + "…";
            }
        }
        return "";
    }

    private function drawRow(dc as Graphics.Dc, yTop as Number, font as Graphics.FontType, color as Number, candidates as Array) as Void {
        var fh = dc.getFontHeight(font);
        var maxW = availWidth(yTop, fh);
        var text = fitText(dc, font, candidates, maxW);
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.drawText(_fitCx, yTop, font, text, Graphics.TEXT_JUSTIFY_CENTER);
    }

    private function stripGpsPrefix(s as String) as String {
        var out = s;
        if (out.length() >= 3 && out.substring(0, 3).toUpper().compareTo("GPS") == 0) {
            out = out.substring(3, null);
        }
        while (out.length() > 0) {
            var c0 = out.substring(0, 1);
            if (c0.compareTo(" ") == 0 || c0.compareTo(":") == 0) {
                out = out.substring(1, null);
            } else {
                break;
            }
        }
        return out;
    }

    private function compactSector(s as String) as String {
        var chars = s.toCharArray();
        var out = "";
        var afterComma = false;
        for (var i = 0; i < chars.size(); i++) {
            var code = chars[i].toNumber();
            if (afterComma && code == 32) {
                afterComma = false;
            } else {
                afterComma = (code == 44);
                out += chars[i].toString();
            }
        }
        return out;
    }

    private function stripSpaces(s as String) as String {
        var chars = s.toCharArray();
        var out = "";
        for (var i = 0; i < chars.size(); i++) {
            if (chars[i].toNumber() != 32) {
                out += chars[i].toString();
            }
        }
        return out;
    }

    private function trimDecimals(s as String, maxFrac as Number) as String {
        var chars = s.toCharArray();
        var out = "";
        var inFrac = false;
        var fracCount = 0;
        for (var i = 0; i < chars.size(); i++) {
            var code = chars[i].toNumber();
            if (code == 46) {
                inFrac = true;
                fracCount = 0;
                out += chars[i].toString();
            } else if (code >= 48 && code <= 57) {
                if (inFrac) {
                    fracCount += 1;
                }
                if (!inFrac || fracCount <= maxFrac) {
                    out += chars[i].toString();
                }
            } else {
                inFrac = false;
                fracCount = 0;
                out += chars[i].toString();
            }
        }
        return out;
    }

    private function isSyncStale(vigil as Dictionary?) as Boolean {
        var rxTs = rxTimestamp();
        if (!(rxTs instanceof Number)) {
            return true;
        }
        var now = Time.now().value();
        var rxAge = now - (rxTs as Number);
        if (rxAge < 0) {
            rxAge = 0;
        }
        // The phone payload's own ts also counts: stale when either the link or
        // the phone's last data refresh is over an hour old.
        var ts = getInt(vigil, "ts", 0);
        var tsAge = 0;
        if (ts > 0) {
            tsAge = now - ts;
            if (tsAge < 0) {
                tsAge = 0;
            }
        }
        var maxAge = rxAge;
        if (tsAge > maxAge) {
            maxAge = tsAge;
        }
        return maxAge > STALE_SYNC_SEC;
    }

    private function staleSyncCandidates(phoneConnected as Boolean, vigil as Dictionary?) as Array {
        var rxTs = rxTimestamp();
        if (rxTs instanceof Number) {
            var now = Time.now().value();
            var rxAge = now - (rxTs as Number);
            if (rxAge < 0) {
                rxAge = 0;
            }
            if (rxAge > STALE_SYNC_SEC) {
                var ageStr = "";
                if (rxAge < 3600) {
                    ageStr = (rxAge / 60).toString() + "M";
                } else {
                    ageStr = (rxAge / 3600).toString() + "H";
                }
                return ["LAST SYNC " + ageStr + " AGO", "SYNC " + ageStr + " AGO"];
            }
            // Link is fresh but the phone's data itself is old
            var ts = getInt(vigil, "ts", 0);
            var tsAge = 0;
            if (ts > 0) {
                tsAge = now - ts;
                if (tsAge < 0) {
                    tsAge = 0;
                }
            }
            var dataAgeStr = "";
            if (tsAge < 3600) {
                dataAgeStr = (tsAge / 60).toString() + "M";
            } else {
                dataAgeStr = (tsAge / 3600).toString() + "H";
            }
            return ["PHONE DATA " + dataAgeStr + " OLD", "DATA " + dataAgeStr + " OLD"];
        }
        if (!phoneConnected) {
            return ["PHONE DISCONNECTED", "NO PHONE"];
        }
        var errCode = Storage.getValue("vigil_err");
        if (errCode instanceof Number) {
            var codeStr = (errCode as Number).toString();
            return ["WAIT BRIDGE (" + codeStr + ")", "BRIDGE " + codeStr];
        }
        return ["AWAITING VIGIL SYNC", "AWAITING SYNC"];
    }

    private function sarFooterCandidates(isStatute as Boolean) as Array {
        var trend = readBaroTrendHpa();
        var trendStr = "--";
        if (trend != null) {
            trendStr = (trend as Float).format("%+.1f");
        }
        var elevStr = elevationLabel(isStatute);
        if (trend != null) {
            return [
                elevStr + "  BARO " + trendStr,
                elevStr + " BARO " + trendStr,
                elevStr + " " + trendStr + "HPA",
                elevStr + " " + trendStr
            ];
        }
        return [
            elevStr + "  BARO " + trendStr,
            elevStr + " BARO " + trendStr,
            elevStr + " " + trendStr
        ];
    }

    private function elevationLabel(isStatute as Boolean) as String {
        var elevM = readElevationMeters();
        if (elevM == null) {
            return "ELEV --";
        }
        var em = elevM as Number;
        if (isStatute) {
            return ((em * 3.28084).toNumber()).toString() + "FT";
        }
        return em.toString() + "M";
    }

    private function readElevationMeters() as Number? {
        var act = Activity.getActivityInfo();
        if (act != null && act.altitude != null) {
            return (act.altitude as Float).toNumber();
        }
        if (Toybox.SensorHistory has :getElevationHistory) {
            var iter = SensorHistory.getElevationHistory({ :period => 1 });
            var sample = iter.next();
            if (sample != null && sample.data != null) {
                var d = sample.data;
                if (d instanceof Float) {
                    return (d as Float).toNumber();
                }
                if (d instanceof Number) {
                    return d as Number;
                }
            }
        }
        return null;
    }

    private function readBaroTrendHpa() as Float? {
        var now = Time.now().value();
        if (_baroTrendAt > 0 && now - _baroTrendAt <= 300) {
            return _baroTrendHpa;
        }
        _baroTrendAt = now;
        _baroTrendHpa = null;
        if (!(Toybox.SensorHistory has :getPressureHistory)) {
            return null;
        }
        var iter = SensorHistory.getPressureHistory({
            :period => new Time.Duration(3 * 3600),
            :order => SensorHistory.ORDER_NEWEST_FIRST
        });
        var newestWhen = null;
        var oldestWhen = null;
        var newestPa = null;
        var oldestPa = null;
        var sample = iter.next();
        while (sample != null) {
            var d = sample.data;
            var val = null;
            if (d instanceof Number) {
                val = (d as Number).toFloat();
            } else if (d instanceof Float) {
                val = d as Float;
            }
            if (val != null) {
                if (newestPa == null) {
                    newestPa = val;
                    newestWhen = sample.when;
                }
                oldestPa = val;
                oldestWhen = sample.when;
            }
            sample = iter.next();
        }
        if (newestPa == null || oldestPa == null || newestWhen == null || oldestWhen == null) {
            return null;
        }
        var spanSec = (newestWhen as Time.Moment).value() - (oldestWhen as Time.Moment).value();
        if (spanSec < 1800) {
            return null;
        }
        _baroTrendHpa = ((newestPa as Float) - (oldestPa as Float)) / 100.0;
        _baroSpanSec = spanSec;
        return _baroTrendHpa;
    }

    private function readElevation3hAgo(fallback as Number) as Number {
        if (!(Toybox.SensorHistory has :getElevationHistory)) {
            return fallback;
        }
        var iter = SensorHistory.getElevationHistory({
            :period => new Time.Duration(3 * 3600),
            :order => SensorHistory.ORDER_OLDEST_FIRST
        });
        var sample = iter.next();
        while (sample != null) {
            var d = sample.data;
            if (d instanceof Float) {
                return (d as Float).toNumber();
            }
            if (d instanceof Number) {
                return d as Number;
            }
            sample = iter.next();
        }
        return fallback;
    }

    // 6-hour outlook line: phone supplies air temperature, wind, cloud and history;
    // the watch supplies station pressure, its 3-hour change and elevation.
    private function forecastLines(vigil as Dictionary?) as Array? {
        if (vigil == null) {
            return null;
        }
        var now = Time.now().value();
        var ts = getInt(vigil, "ts", 0);
        if (_fcAt > 0 && now - _fcAt <= 300 && ts == _fcTs) {
            return _fcLines;
        }
        _fcAt = now;
        _fcTs = ts;
        _fcLines = null;
        var fx = (vigil as Dictionary)["fx"];
        if (!(fx instanceof Array) || (fx as Array).size() < 17) {
            return null;
        }
        var a = fx as Array;
        var ps = null;
        var ps3 = null;
        var z = null;
        var z3 = null;
        var dark = getNum(a[15], 1.0) == 0.0;
        if (_sunMoment != null) {
            dark = _sunLabel.equals("SUNRISE");
        }
        var dbg = VigilDebug.fixture();
        var sens = (dbg != null) ? (dbg as Dictionary)["sensors"] : null;
        if (sens instanceof Dictionary) {
            var sd = sens as Dictionary;
            ps = sd["ps"];
            ps3 = sd["ps3"];
            z = sd["z"];
            z3 = sd["z3"];
            if (sd.hasKey("dark")) {
                dark = getNum(sd["dark"], 0.0) != 0.0;
            }
        } else {
            var hpa = readWatchBarometerHpa();
            var el = readElevationMeters();
            if (hpa == null || el == null) {
                return null;
            }
            ps = hpa;
            z = el;
            ps3 = hpa;
            var trend = readBaroTrendHpa();
            if (trend != null && _baroSpanSec >= 1800) {
                ps3 = (hpa as Float) - (trend as Float) * 10800.0 / _baroSpanSec;
            }
            z3 = readElevation3hAgo(el as Number);
        }
        var ltD = getNum((vigil as Dictionary)["ltK"], -1.0);
        if (ts > 0 && now - ts > 1800) {
            ltD = -1.0;
        }
        var inp = {
            "T" => a[0], "Td" => a[1], "V" => a[2], "theta" => a[3], "C" => a[4],
            "r" => a[5], "C24" => a[6], "Th" => a.slice(7, 14), "b" => a[14],
            "dark" => dark, "south" => getNum(a[16], 0.0) != 0.0,
            "month" => Gregorian.info(Time.now(), Time.FORMAT_SHORT).month,
            "ps" => ps, "ps3" => ps3, "z" => z, "z3" => z3,
            "ltD" => ltD, "ltV" => getNum((vigil as Dictionary)["ltV"], 0.0),
            "gust" => (a.size() > 17) ? a[17] : a[2],
            "imp" => getInt(vigil, "imp", 0) != 0
        };
        // Hourly weather codes start at the phone's fetch hour; skip the hours since then.
        var wcv = (vigil as Dictionary)["wc"];
        if (wcv instanceof Array) {
            var skip = (ts > 0 && now > ts) ? (now - ts) / 3600 : 0;
            if (skip < (wcv as Array).size()) {
                inp["wc"] = (wcv as Array).slice(skip, null);
            }
        }
        // Hourly cloud cover forecast (percent), same indexing as the weather codes.
        var ccv = (vigil as Dictionary)["cc"];
        if (ccv instanceof Array) {
            var ccSkip = (ts > 0 && now > ts) ? (now - ts) / 3600 : 0;
            var ccOut = [];
            for (var ci = ccSkip; ci < (ccv as Array).size(); ci++) {
                ccOut.add(getNum((ccv as Array)[ci], 0.0) / 100.0);
            }
            if (ccOut.size() > 0) {
                inp["cc"] = ccOut;
            }
        }
        try {
            var res = VigilForecast.compute(inp);
            _fcLines = res["lines"] as Array;
        } catch (ex) {
            _fcLines = null;
        }
        return _fcLines;
    }

    private function getNum(v, fallback as Float) as Float {
        if (v instanceof Float) {
            return v as Float;
        }
        if (v instanceof Double) {
            return (v as Double).toFloat();
        }
        if (v instanceof Number) {
            return (v as Number).toFloat();
        }
        if (v instanceof Lang.Long) {
            return (v as Lang.Long).toFloat();
        }
        return fallback;
    }

    private function replaceFirst(s as String, from as String, to as String) as String {
        var idx = s.find(from);
        if (idx == null) {
            return s;
        }
        var i = idx as Number;
        return s.substring(0, i) + to + s.substring(i + from.length(), s.length());
    }

    private function readHeartRate() as Number? {
        var act = Activity.getActivityInfo();
        if (act != null && act.currentHeartRate != null) {
            return act.currentHeartRate;
        }
        if (Toybox.ActivityMonitor has :getHeartRateHistory) {
            var iter = ActivityMonitor.getHeartRateHistory(1, true);
            var sample = iter.next();
            if (sample != null && sample.heartRate != ActivityMonitor.INVALID_HR_SAMPLE) {
                return sample.heartRate;
            }
        }
        return null;
    }

    private function readWatchBarometerHpa() as Float? {
        var act = Activity.getActivityInfo();
        if (act != null && act.ambientPressure != null) {
            return (act.ambientPressure as Float) / 100.0;
        }
        if (Toybox.SensorHistory has :getPressureHistory) {
            var iter = SensorHistory.getPressureHistory({ :period => 1 });
            var sample = iter.next();
            if (sample != null && sample.data != null) {
                return (sample.data as Number).toFloat() / 100.0;
            }
        }
        return null;
    }

    private function watchSectorText(vigil as Dictionary?) as String {
        var phoneSec = getString(vigil, "sec", "");
        var absent = phoneSec.length() == 0
            || phoneSec == "NO SECTOR"
            || phoneSec == "VIGIL READY";
        var fix = readWatchFix();
        if (absent) {
            if (fix != null) {
                return watchFixCoordText(fix as Array);
            }
            return "VIGIL READY";
        }
        if (!isCoordString(phoneSec)) {
            return phoneSec;
        }
        var phoneTs = getInt(vigil, "ts", 0);
        if (phoneTs == 0) {
            var rx = Storage.getValue("vigil_rx_ts");
            if (rx instanceof Number) {
                phoneTs = rx as Number;
            }
        }
        if (fix != null) {
            var f = fix as Array;
            var wWhen = f[2] as Number;
            if (wWhen > 0 && wWhen >= phoneTs) {
                return watchFixCoordText(f);
            }
        }
        return phoneSec;
    }

    private function watchFixCoordText(fix as Array) as String {
        return (fix[0] as Number).format("%.5f") + "," + (fix[1] as Number).format("%.5f");
    }

    private function isCoordString(s as String) as Boolean {
        if (s.length() == 0) {
            return false;
        }
        if (s.find(",") == null) {
            return false;
        }
        var code = s.toCharArray()[0].toNumber();
        if (code == 43 || code == 45) {
            return true;
        }
        return code >= 48 && code <= 57;
    }

    private function parsePhoneCoords(s as String) as Array? {
        if (!isCoordString(s)) {
            return null;
        }
        var parts = s.split(",", null);
        if (parts.size() < 2) {
            return null;
        }
        var lat = stripSpaces(parts[0] as String).toFloat();
        var lon = stripSpaces(parts[1] as String).toFloat();
        if (lat == null || lon == null) {
            return null;
        }
        var la = lat as Float;
        var lo = lon as Float;
        if (la < -90.0 || la > 90.0 || lo < -180.0 || lo > 180.0) {
            return null;
        }
        return [la, lo];
    }

    private function readWatchFix() as Array? {
        var now = Time.now().value();
        if (_wfix != null && now - _wfixAt <= 60) {
            return _wfix;
        }
        _wfixAt = now;
        var result = null;
        var info = null;
        try {
            if (Toybox.Position has :getInfo) {
                info = Position.getInfo();
            }
        } catch (ex) {
            info = null;
        }
        if (info != null && info.position != null && info.accuracy != Position.QUALITY_NOT_AVAILABLE) {
            var pos = info.position as Position.Location;
            var deg = pos.toDegrees();
            var whenSec = 0;
            if (info.when != null) {
                whenSec = (info.when as Time.Moment).value();
            }
            result = [deg[0], deg[1], whenSec];
            if (whenSec > 0) {
                var prev = Storage.getValue("vigil_wfix");
                var same = false;
                if (prev instanceof Array && (prev as Array).size() >= 3) {
                    var pa = prev as Array;
                    same = ((pa[0] as Number).toFloat() == (deg[0] as Number).toFloat())
                        && ((pa[1] as Number).toFloat() == (deg[1] as Number).toFloat())
                        && ((pa[2] as Number).toFloat() == whenSec.toFloat());
                }
                if (!same) {
                    Storage.setValue("vigil_wfix", [deg[0], deg[1], whenSec]);
                }
            }
        }
        if (result == null) {
            var stored = Storage.getValue("vigil_wfix");
            if (stored instanceof Array && (stored as Array).size() >= 3) {
                result = stored as Array;
            }
        }
        _wfix = result;
        return result;
    }

    private function refreshWatchSun(vigil as Dictionary?) as Void {
        var now = Time.now().value();
        if (_sunMoment != null
            && now <= _sunEventAt
            && now - _sunComputedAt <= 600) {
            return;
        }
        _sunMoment = null;
        _sunLabel = "";
        _sunEventAt = 0;
        _sunComputedAt = now;
        var loc = null;
        var fix = readWatchFix();
        if (fix != null) {
            var f = fix as Array;
            loc = new Position.Location({
                :latitude => (f[0] as Number),
                :longitude => (f[1] as Number),
                :format => :degrees
            });
        } else {
            var pc = parsePhoneCoords(getString(vigil, "sec", ""));
            if (pc != null) {
                var p = pc as Array;
                loc = new Position.Location({
                    :latitude => (p[0] as Number),
                    :longitude => (p[1] as Number),
                    :format => :degrees
                });
            }
        }
        if (loc == null) {
            return;
        }
        if (!(Toybox.Weather has :getSunrise) || !(Toybox.Weather has :getSunset)) {
            return;
        }
        try {
            var nowM = Time.now();
            var sr = Weather.getSunrise(loc as Position.Location, nowM);
            var ss = Weather.getSunset(loc as Position.Location, nowM);
            var ev = null;
            var lbl = "";
            if (sr != null && nowM.value() < (sr as Time.Moment).value()) {
                ev = sr;
                lbl = "SUNRISE";
            } else if (ss != null && nowM.value() < (ss as Time.Moment).value()) {
                ev = ss;
                lbl = "SUNSET";
            } else {
                var tm = nowM.add(new Time.Duration(86400));
                var sr2 = Weather.getSunrise(loc as Position.Location, tm);
                if (sr2 != null) {
                    ev = sr2;
                    lbl = "SUNRISE";
                }
            }
            if (ev != null) {
                _sunMoment = ev as Time.Moment;
                _sunLabel = lbl;
                _sunEventAt = (ev as Time.Moment).value();
            }
        } catch (ex) {
            _sunMoment = null;
        }
    }

    private function rxTimestamp() {
        if (VigilDebug.fixture() != null) {
            return Time.now().value();
        }
        return Storage.getValue("vigil_rx_ts");
    }

    private function loadVigilData() as Dictionary? {
        var dbg = VigilDebug.fixture();
        if (dbg != null) {
            return (dbg as Dictionary)["vigil"] as Dictionary;
        }
        var raw = Storage.getValue("vigil_data");
        if (raw instanceof Dictionary) {
            return raw as Dictionary;
        }
        return null;
    }

    private function getInt(dict as Dictionary?, key as String, fallback as Number) as Number {
        if (dict == null || !dict.hasKey(key)) {
            return fallback;
        }
        var v = dict[key];
        if (v instanceof Lang.Long) {
            return (v as Lang.Long).toNumber();
        }
        if (v instanceof Number) {
            return v as Number;
        }
        if (v instanceof Float) {
            return (v as Float).toNumber();
        }
        return fallback;
    }

    private function getString(dict as Dictionary?, key as String, fallback as String) as String {
        if (dict == null || !dict.hasKey(key)) {
            return fallback;
        }
        var v = dict[key];
        if (v instanceof String) {
            return v as String;
        }
        return fallback;
    }

    private function getBoolProp(key as String, fallback as Boolean) as Boolean {
        try {
            var v = Properties.getValue(key);
            if (v instanceof Boolean) {
                return v as Boolean;
            }
        } catch (ex) {
            return fallback;
        }
        return fallback;
    }
}
