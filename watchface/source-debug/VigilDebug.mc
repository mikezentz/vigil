import Toybox.Lang;
import Toybox.Time;
import Toybox.WatchUi;

// Debug builds (monkey-debug.jungle) can replace the phone bridge and the watch
// sensors with resources-debug/fixture/fixture.json, so a test case costs a rebuild
// instead of a 5-minute background sync. An empty fixture ({}) leaves the real
// bridge path in place.
//
// { "vigil":   { ...bridge payload..., "tsAgo": seconds, "ltAgo": seconds },
//   "sensors": { "ps": hPa, "ps3": hPa, "z": m, "z3": m, "dark": 0|1 } }
module VigilDebug {
    var _loaded as Boolean = false;
    var _fixture as Dictionary? = null;

    function fixture() as Dictionary? {
        if (_loaded) {
            return _fixture;
        }
        _loaded = true;
        var raw = WatchUi.loadResource(Rez.JsonData.Fixture);
        if (raw instanceof Dictionary && (raw as Dictionary)["vigil"] instanceof Dictionary) {
            var vigil = (raw as Dictionary)["vigil"] as Dictionary;
            var now = Time.now().value();
            if (vigil["tsAgo"] instanceof Number) {
                vigil["ts"] = now - (vigil["tsAgo"] as Number);
            }
            if (vigil["ltAgo"] instanceof Number) {
                vigil["ltTs"] = now - (vigil["ltAgo"] as Number);
            }
            _fixture = raw as Dictionary;
        }
        return _fixture;
    }
}
