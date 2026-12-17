import Toybox.Application;
import Toybox.Application.Properties;
import Toybox.Application.Storage;
import Toybox.Background;
import Toybox.Lang;
import Toybox.System;
import Toybox.Time;
import Toybox.WatchUi;

(:background)
class VigilWatchApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state as Dictionary?) as Void {
        registerBackgroundSync();
    }

    function onStop(state as Dictionary?) as Void {
    }

    function getInitialView() as [Views] or [Views, InputDelegates] {
        registerBackgroundSync();
        return [ new VigilWatchView() ];
    }

    function getServiceDelegate() as [System.ServiceDelegate] {
        return [ new VigilBackgroundService() ];
    }

    function onBackgroundData(data as Application.PersistableType) as Void {
        if (data instanceof Dictionary) {
            var dict = data as Dictionary;
            if (dict.hasKey("v")) {
                Storage.setValue("vigil_data", dict);
                Storage.setValue("vigil_rx_ts", Time.now().value());
                Storage.deleteValue("vigil_err");
            } else if (dict.hasKey("err")) {
                Storage.setValue("vigil_err", dict["err"]);
            }
            WatchUi.requestUpdate();
        }
    }

    function onSettingsChanged() as Void {
        registerBackgroundSync();
        WatchUi.requestUpdate();
    }

    private function registerBackgroundSync() as Void {
        if (!(Toybox.System has :ServiceDelegate)) {
            return;
        }
        var mins = 5;
        try {
            var prop = Properties.getValue("syncMinutes");
            if (prop instanceof Number && prop >= 5) {
                mins = prop;
            }
        } catch (ex) {
            mins = 5;
        }
        try {
            Background.registerForTemporalEvent(new Time.Duration(mins * 60));
        } catch (ex) {
            // Temporal event already registered or unavailable in this context
        }
    }
}

function getApp() as VigilWatchApp {
    return Application.getApp() as VigilWatchApp;
}
