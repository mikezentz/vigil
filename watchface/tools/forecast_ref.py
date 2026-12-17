#!/usr/bin/env python3
"""Reference implementation of the Vigil 6-hour weather outlook.

The watch face (source/VigilForecast.mc) must produce the same results as this
file for every case in forecast_vectors.json. Regenerate the vectors with:

    python3 tools/forecast_ref.py > tools/forecast_vectors.json

Units: degC, hPa, m/s, km, hours; cloud 0..1; precipitation rate mm/h.
"""
import json
import math
import sys

P_MIN = 950.0
P_MAX = 1050.0
B_REF = 0.09
ONSET_THRESHOLD = 0.30
Q = [0.05, 0.12, 0.19, 0.29, 0.49]
WIND_W = [5.2, 3.2, -1.1, -5.2, -11.5, -7.3, -3.2, 0.9]  # N NE E SE S SW W NW


def rnd(x):
    """Round half away from zero (matches Monkey C Math.round)."""
    return int(math.floor(x + 0.5)) if x >= 0 else -int(math.floor(-x + 0.5))


def clamp(x, lo, hi):
    return lo if x < lo else hi if x > hi else x


def logit(x):
    return math.log(x / (1.0 - x))


def sigmoid(x):
    return 1.0 / (1.0 + math.exp(-x))


def sea_level(ps, z, t):
    return ps * (1.0 - 0.0065 * z / (t + 0.0065 * z + 273.15)) ** -5.257


def wind_term(theta, v, south):
    if theta is None or v < 0.5:
        return 0.0
    if south:
        theta += 180.0
    return WIND_W[int(((theta % 360.0) + 22.5) % 360.0 // 45.0)]


def outlook_level(p, r, cloud, w, summer):
    s = 0.0
    if summer:
        s = 3.2 if r >= 0.1 else -3.2 if r <= -0.1 else 0.0
    pz = 950.0 + 100.0 * (p - P_MIN) / (P_MAX - P_MIN) + w + s
    if r >= 0.1:
        z = rnd(0.1740 * (1031.40 - pz))
        lvl = 0 if z <= 4 else 1 if z <= 7 else 2 if z <= 10 else 3 if z <= 12 else 4
    elif r <= -0.1:
        z = rnd(0.1553 * (1029.95 - pz))
        lvl = 0 if z <= 1 else 1 if z <= 3 else 2 if z == 4 else 3 if z == 5 else 4
    else:
        z = rnd(0.2314 * (1030.81 - pz))
        lvl = 0 if z <= 3 else 1 if z <= 7 else 2 if z <= 10 else 3 if z <= 12 else 4
    if cloud > 0.85 and r <= -0.1:
        lvl = min(lvl + 1, 4)
    if cloud < 0.25:
        lvl = max(lvl - 1, 0)
    return lvl


def precip_type(tw):
    return "SNOW" if tw <= 0.5 else "RAIN/SNOW" if tw <= 2.0 else "RAIN"


def sky_cat(c):
    return 0 if c < 0.25 else 1 if c <= 0.6 else 2


def hrs(n):
    return "IN 1HR" if n == 1 else "IN %dHRS" % n


def compute(i):
    t, td, v, theta = i["T"], i["Td"], i["V"], i.get("theta")
    c, r_now, c24, th = i["C"], i["r"], i["C24"], i["Th"]
    b = clamp(i.get("b", B_REF), 0.01, 0.9)
    dark, south, month = i["dark"], i["south"], i["month"]
    summer = (month >= 10 or month <= 3) if south else (4 <= month <= 9)

    # 1. Pressure
    p = sea_level(i["ps"], i["z"], t)
    p3 = sea_level(i["ps3"], i["z3"], t)
    rate = (p - p3) / 3.0

    # 4-5. Temperature, dew point, wet bulb, type (index 0 = now)
    k = clamp((1.0 - 0.6 * c) / (1.0 - 0.6 * c24), 0.5, 2.0)
    t_h, td_h, tw_h, typ = [t], [min(td, t)], [], []
    for h in range(1, 7):
        t_h.append(t + 0.7 * k * (th[h] - th[0]))
        td_h.append(min(td, t_h[h]))
    for h in range(0, 7):
        tw_h.append(t_h[h] - (t_h[h] - td_h[h]) / 3.0)
        typ.append(precip_type(tw_h[h]))

    # 1-3, 6. Hourly pressure, sky, outlook level, chance
    w = wind_term(theta, v, south)
    p_h, c_h, lvl, pop, cum = [p], [clamp(c, 0.0, 1.0)], [None], [None], [0.0]
    dry = 1.0
    for h in range(1, 7):
        p_h.append(p + 5.0 * rate * (1.0 - math.exp(-h / 5.0)))
        r_h = rate * math.exp(-h / 5.0)
        c_h.append(clamp(c - 0.1 * rate * h, 0.0, 1.0))
        lvl.append(outlook_level(p_h[h], r_h, c_h[h], w, summer))
        pop.append(sigmoid(logit(Q[lvl[h]]) + logit(b) - logit(B_REF)))
        dry *= (1.0 - pop[h]) ** (1.0 / 6.0)
        cum.append(1.0 - dry)

    onset = None
    if r_now <= 0:
        for h in range(1, 7):
            if cum[h] >= ONSET_THRESHOLD:
                onset = h
                break

    fog = [dark and v < 2.0 and (t_h[h] - td_h[h]) < 1.0 for h in range(0, 7)]
    wind_up = abs(3.0 * rate) >= 3.0

    # 7. Thunderstorm
    d, lv = i.get("ltD"), i.get("ltV", 0.0)
    storm = None
    if d is not None:
        if d <= 16.0:
            storm = 0
        elif lv > 0 and d / lv <= 6.0:
            storm = max(1, int(math.ceil(d / lv)))

    snow_mm = 0.0
    if r_now > 0 and typ[1] == "SNOW":
        tw = tw_h[1]
        snow_mm = 2.0 * r_now * (8.0 if tw > -2.0 else 12.0 if tw >= -6.0 else 15.0)

    # Message: change and impact only
    text = None
    if storm == 0:
        text = "THUNDERSTORM"
    elif storm is not None:
        text = "THUNDERSTORM " + hrs(storm)
    elif r_now > 0:
        if typ[0] == "SNOW":
            sev = "LIGHT" if r_now < 1.0 else "MODERATE" if r_now < 2.5 else "HEAVY"
        else:
            sev = "LIGHT" if r_now < 2.5 else "MODERATE" if r_now < 7.6 else "HEAVY"
        for h in range(1, 7):
            if typ[h] != typ[0]:
                text = "%s %s %s" % (sev, typ[h], hrs(h))
                break
        if text is None:
            for h in range(3, 7):
                if lvl[h] <= 1 and rate >= 0.1:
                    text = "%s ENDING %s" % (typ[0], hrs(h))
                    break
        if text is None:
            text = "%s %s" % (sev, typ[0])
    elif onset is not None:
        pp = pop[onset]
        sev = ("HEAVY" if rate <= -1.0 or pp >= 0.70
               else "MODERATE" if rate <= -0.5 or pp >= 0.50 else "LIGHT")
        text = "%s %s %s" % (sev, typ[onset], hrs(onset))
    elif fog[0]:
        text = "FOG"
    else:
        for h in range(1, 7):
            if fog[h]:
                text = "FOG " + hrs(h)
                break
    if text is None and wind_up:
        text = "WIND INCREASING"
    if text is None:
        now_cat = sky_cat(c_h[0])
        for h in range(1, 7):
            cat = sky_cat(c_h[h])
            if cat == 2 and now_cat != 2:
                text = "CLOUDS " + hrs(h)
                break
            if cat == 0 and now_cat != 0:
                text = "CLEARING " + hrs(h)
                break
    if text is None:
        if c_h[0] < 0.25:
            text = "CLEAR" if dark else "CLEAR AND SUNNY"
        elif c_h[0] <= 0.6:
            text = "PARTLY CLOUDY"
        else:
            text = "OVERCAST" if c_h[0] > 0.85 else "CLOUDY"

    return {
        "text": text,
        "p": round(p, 2), "R": round(rate, 3),
        "L": lvl[1:], "pop": [round(x, 3) for x in pop[1:]],
        "cum": [round(x, 3) for x in cum[1:]], "onset": onset,
        "T": [round(x, 2) for x in t_h[1:]], "type": typ,
        "C": [round(x, 2) for x in c_h[1:]],
        "storm": storm, "snow_mm": round(snow_mm, 1), "wind_up": wind_up,
    }


def case(name, **kw):
    base = dict(T=10.0, Td=4.0, V=3.0, theta=270.0, C=0.4, r=0.0, C24=0.4,
                Th=[10.0, 10.0, 10.0, 10.0, 10.0, 10.0, 10.0], b=0.09,
                dark=False, south=False, month=12,
                ps=1015.0, ps3=1015.0, z=0.0, z3=0.0, ltD=None, ltV=0.0)
    base.update(kw)
    return {"name": name, "in": base}


CASES = [
    case("steady_partly_cloudy"),
    case("clear_sunny_day", C=0.05, C24=0.05, ps=1028.0, ps3=1028.0),
    case("clear_night", C=0.05, C24=0.05, ps=1028.0, ps3=1028.0, dark=True, Td=-5.0),
    case("overcast_steady", C=0.95, C24=0.95, ps=1022.0, ps3=1022.0, theta=0.0),
    case("cloudy_steady", C=0.75, C24=0.75, ps=1024.0, ps3=1024.0, theta=0.0),
    case("slow_fall_rain_late", C=0.9, ps=1004.0, ps3=1005.5, theta=180.0),
    case("fast_fall_heavy_rain", C=0.9, ps=996.0, ps3=1000.5, theta=180.0, b=0.2),
    case("fall_snow_cold", T=-4.0, Td=-6.0, C=0.9, ps=1000.0, ps3=1003.0, theta=135.0,
         Th=[-4.0, -4.5, -5.0, -5.5, -6.0, -6.0, -6.5], b=0.15),
    case("fall_mix_near_zero", T=2.5, Td=1.0, C=0.9, ps=1000.0, ps3=1003.0, theta=135.0, b=0.15),
    case("wet_climate_light", C=0.7, ps=1012.0, ps3=1012.6, theta=225.0, b=0.35),
    case("dry_climate_no_rain", C=0.9, ps=1004.0, ps3=1005.5, theta=180.0, b=0.03),
    case("raining_now_steady", r=1.2, C=1.0, ps=1002.0, ps3=1002.0, theta=180.0),
    case("heavy_rain_now", r=9.0, C=1.0, ps=998.0, ps3=1000.0, theta=180.0),
    case("heavy_snow_now", T=-5.0, Td=-6.0, r=3.0, C=1.0, ps=1000.0, ps3=1001.0,
         Th=[-5.0, -5.0, -5.5, -5.5, -6.0, -6.0, -6.0]),
    case("rain_turning_to_snow", T=3.5, Td=2.5, r=2.0, C=1.0, ps=1001.0, ps3=1002.0,
         Th=[6.0, 4.5, 3.0, 1.5, 0.5, 0.0, -0.5]),
    case("rain_ending_rising", r=0.8, C=0.9, ps=1026.0, ps3=1021.0, theta=315.0),
    case("fog_now", T=3.0, Td=2.6, V=1.0, C=0.3, dark=True, ps=1030.0, ps3=1030.0, theta=0.0),
    case("fog_later", T=5.0, Td=2.5, V=1.0, C=0.2, C24=0.2, dark=True, ps=1030.0, ps3=1030.0,
         theta=0.0, Th=[5.0, 4.0, 3.0, 2.0, 1.0, 0.5, 0.0]),
    case("wind_increasing_rise", C=0.1, C24=0.1, ps=1032.0, ps3=1028.5, theta=0.0),
    case("clouds_arriving", C=0.45, ps=1030.0, ps3=1031.8, theta=0.0, b=0.03),
    case("clearing_sky", C=0.5, ps=1030.0, ps3=1027.6, theta=0.0),
    case("storm_now", ltD=9.0, ltV=0.0),
    case("storm_approaching", ltD=45.0, ltV=18.0),
    case("storm_receding", ltD=45.0, ltV=-10.0),
    case("storm_too_slow", ltD=60.0, ltV=5.0),
    case("mountain_station", T=-2.0, Td=-8.0, C=0.3, ps=842.0, ps3=842.0, z=1609.0, z3=1609.0),
    case("mountain_falling", T=-2.0, Td=-4.0, C=0.9, ps=838.0, ps3=841.0, z=1609.0, z3=1609.0,
         theta=90.0, Th=[-2.0, -2.5, -3.0, -3.5, -4.0, -4.5, -5.0], b=0.12),
    case("climbed_300m_no_weather_change", ps=965.0, ps3=1000.0, z=420.0, z3=120.0),
    case("southern_summer_fall", south=True, month=1, C=0.9, ps=1003.0, ps3=1005.0, theta=0.0),
    case("northern_summer_rise", month=7, C=0.3, ps=1015.0, ps3=1013.5, theta=315.0),
    case("calm_wind", V=0.2, theta=180.0, C=0.9, ps=1004.0, ps3=1005.5),
]

if __name__ == "__main__":
    out = []
    for cs in CASES:
        cs["out"] = compute(dict(cs["in"]))
        out.append(cs)
    if len(sys.argv) > 1 and sys.argv[1] == "--table":
        for cs in out:
            o = cs["out"]
            print("%-32s %-28s p=%7.2f R=%+.2f L=%s cum6=%.2f onset=%s" % (
                cs["name"], o["text"], o["p"], o["R"], o["L"], o["cum"][-1], o["onset"]))
    else:
        json.dump(out, sys.stdout, indent=1)
        print()
