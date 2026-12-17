import Toybox.Activity;
import Toybox.ActivityMonitor;
import Toybox.Application.Properties;
import Toybox.Application.Storage;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.SensorHistory;
import Toybox.System;
import Toybox.Time;
import Toybox.Time.Gregorian;
import Toybox.WatchUi;

class VigilWatchView extends WatchUi.WatchFace {

    private var _isSleeping as Boolean = false;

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
        drawThreatArc(dc, cx, cy, (w / 2) - (isAmoledHiRes ? 15 : 10), isAmoledHiRes ? 9 : 6, score, threatColor);

        // Top Sector & Threat Posture Badge
        var levelStr = getString(vigil, "lvl", "STANDBY");
        var sectorStr = getString(vigil, "sec", "VIGIL READY");
        var topBadge = (bleCount > 0)
            ? ("BLE TRACKER x" + bleCount.toString())
            : (levelStr + " • " + score.toString());

        var fontBadge = isAmoledHiRes ? Graphics.FONT_XTINY : Graphics.FONT_XTINY;
        dc.setColor(threatColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.13).toNumber(), fontBadge, topBadge, Graphics.TEXT_JUSTIFY_CENTER);

        dc.setColor(0x94A3B8, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.21).toNumber(), Graphics.FONT_XTINY, truncateText(sectorStr, isAmoledHiRes ? 18 : 14), Graphics.TEXT_JUSTIFY_CENTER);

        // Hero Digital Clock
        var timeStr = formatTime(clockTime, deviceSettings.is24Hour);
        var timeFont = isAmoledHiRes ? Graphics.FONT_NUMBER_THAI_HOT : Graphics.FONT_NUMBER_HOT;
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.44).toNumber(), timeFont, timeStr, Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        // Seconds (only when awake)
        var showSeconds = getBoolProp("showSeconds", true);
        if (!_isSleeping && showSeconds) {
            var secStr = clockTime.sec.format("%02d");
            dc.setColor(threatColor, Graphics.COLOR_TRANSPARENT);
            dc.drawText(
                cx + (isAmoledHiRes ? 118 : 74),
                (h * 0.47).toNumber(),
                Graphics.FONT_XTINY,
                secStr,
                Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER
            );
        }

        // Date + Watch Battery + Live HR Row
        var nowInfo = Gregorian.info(Time.now(), Time.FORMAT_MEDIUM);
        var dateStr = nowInfo.day_of_week.toUpper() + " " + nowInfo.day.format("%02d") + " " + nowInfo.month.toUpper();
        var battPct = System.getSystemStats().battery.toNumber();
        var hrVal = readHeartRate();
        var statusLine = dateStr + "  •  " + battPct.toString() + "%";
        if (hrVal != null) {
            statusLine = statusLine + "  •  " + hrVal.toString() + "bpm";
        }
        dc.setColor(0xCBD5E1, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.59).toNumber(), Graphics.FONT_XTINY, statusLine, Graphics.TEXT_JUSTIFY_CENTER);

        // Horizontal Tactical Divider
        dc.setColor(0x1E293B, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(1);
        var divY = (h * 0.66).toNumber();
        dc.drawLine((w * 0.19).toNumber(), divY, (w * 0.81).toNumber(), divY);

        // Live Vigil Environment Strip: Temp • Wind • AQI (with watch barometer fallback)
        var tempStr = getString(vigil, "temp", "--");
        var windStr = getString(vigil, "wind", "--");
        var aqiVal = getInt(vigil, "aqi", -1);
        var envLine = "";
        if (vigil != null) {
            var aqiPart = (aqiVal >= 0) ? ("AQI " + aqiVal.toString()) : getString(vigil, "pres", "--");
            envLine = tempStr + "  •  " + windStr + "  •  " + aqiPart;
        } else {
            var localPres = readWatchBarometerHpa();
            envLine = (localPres != null)
                ? ("BARO " + localPres.format("%.0f") + " hPa • SYNC PHONE")
                : "ENABLE VIGIL BRIDGE";
        }
        dc.setColor(0xF8FAFC, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.69).toNumber(), Graphics.FONT_XTINY, truncateText(envLine, isAmoledHiRes ? 28 : 22), Graphics.TEXT_JUSTIFY_CENTER);

        // Bottom Alert / Solar Ticker
        var topHazard = getString(vigil, "top", "");
        var sunLbl = getString(vigil, "sunLbl", "");
        var sunAt = getString(vigil, "sunAt", "");
        var sunIn = getString(vigil, "sunIn", "");
        var bottomTicker = "";
        var tickerColor = 0x94A3B8;

        if (bleCount > 0) {
            bottomTicker = "SUSPECTED TRACKER NEARBY";
            tickerColor = 0xEF4444;
        } else if (score >= 45 && topHazard.length() > 0) {
            bottomTicker = topHazard;
            tickerColor = threatColor;
        } else if (sunLbl.length() > 0 && sunAt.length() > 0) {
            bottomTicker = sunLbl + " " + sunAt + " (" + sunIn + ")";
            tickerColor = 0x38BDF8;
        } else if (topHazard.length() > 0) {
            bottomTicker = topHazard;
        } else {
            bottomTicker = "127.0.0.1:8765/vigil.json";
        }
        dc.setColor(tickerColor, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.77).toNumber(), Graphics.FONT_XTINY, truncateText(bottomTicker, isAmoledHiRes ? 24 : 18), Graphics.TEXT_JUSTIFY_CENTER);

        // Sync Age Footer
        var ageText = formatSyncFooter(deviceSettings.phoneConnected);
        dc.setColor(0x64748B, Graphics.COLOR_TRANSPARENT);
        dc.drawText(cx, (h * 0.85).toNumber(), Graphics.FONT_XTINY, ageText, Graphics.TEXT_JUSTIFY_CENTER);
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

    private function formatSyncFooter(phoneConnected as Boolean) as String {
        var rxTs = Storage.getValue("vigil_rx_ts");
        if (rxTs instanceof Number) {
            var ageSec = Time.now().value() - rxTs;
            if (ageSec < 90) {
                return "SYNC JUST NOW";
            }
            var mins = ageSec / 60;
            if (mins < 60) {
                return "SYNC " + mins.toString() + "M AGO";
            }
            var hrs = mins / 60;
            return "SYNC " + hrs.toString() + "H AGO";
        }
        if (!phoneConnected) {
            return "PHONE DISCONNECTED";
        }
        var errCode = Storage.getValue("vigil_err");
        if (errCode instanceof Number) {
            return "WAIT BRIDGE (" + errCode.toString() + ")";
        }
        return "AWAITING VIGIL SYNC";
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
        if (Toybox.SensorHistory has :getPressureHistory) {
            var iter = SensorHistory.getPressureHistory({ :period => 1 });
            var sample = iter.next();
            if (sample != null && sample.data != null) {
                return (sample.data as Number).toFloat() / 100.0;
            }
        }
        return null;
    }

    private function loadVigilData() as Dictionary? {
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

    private function truncateText(text as String, maxLen as Number) as String {
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 1) + "…";
    }
}
