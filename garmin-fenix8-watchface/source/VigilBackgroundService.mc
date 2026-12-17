import Toybox.Application.Properties;
import Toybox.Background;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;

(:background)
class VigilBackgroundService extends System.ServiceDelegate {

    function initialize() {
        ServiceDelegate.initialize();
    }

    function onTemporalEvent() as Void {
        var settings = System.getDeviceSettings();
        if (!settings.phoneConnected) {
            Background.exit({ "err" => -104 });
            return;
        }

        var url = "http://127.0.0.1:8765/vigil.json";
        try {
            var customUrl = Properties.getValue("bridgeUrl");
            if (customUrl instanceof String && customUrl.length() > 7) {
                url = customUrl;
            }
        } catch (ex) {
            // Keep default local phone loopback endpoint
        }

        var options = {
            :method => Communications.HTTP_REQUEST_METHOD_GET,
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON,
            :headers => {
                "Accept" => "application/json"
            }
        };

        Communications.makeWebRequest(
            url,
            null,
            options,
            method(:onReceive)
        );
    }

    function onReceive(
        responseCode as Number,
        data as Dictionary or String or Null
    ) as Void {
        if (responseCode == 200 && data instanceof Dictionary) {
            Background.exit(data as Dictionary);
        } else {
            Background.exit({ "err" => responseCode });
        }
    }
}
