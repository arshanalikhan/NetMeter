"""Convert an `adb backup` of Internet Speed Meter Lite into Net Meter's history file.

    adb backup -f ism.ab -noapk com.internet.speed.meter.lite
    python tools/extract_ism_backup.py ism.ab assets/usage_history.json

The old app stores one float per day in shared_prefs/netdate.xml:
key "1dd-MM-yyyy" = mobile MB, "2dd-MM-yyyy" = Wi-Fi MB.
"""
import datetime, io, json, re, sys, tarfile, zlib

src, out = sys.argv[1], sys.argv[2]
data = open(src, "rb").read().split(b"\n", 4)
if data[3] != b"none":
    sys.exit("Encrypted backups are not supported: make the backup without a password.")
tar = tarfile.open(fileobj=io.BytesIO(zlib.decompress(data[4])))
xml = next(tar.extractfile(m).read().decode() for m in tar.getmembers() if m.name.endswith("sp/netdate.xml"))

days = {}
for key, val in re.findall(r'name="([12]\d\d-\d\d-\d{4})" value="([^"]+)"', xml):
    day = datetime.datetime.strptime(key[1:], "%d-%m-%Y").date().isoformat()
    row = days.setdefault(day, {"date": day, "mobile": 0.0, "wifi": 0.0})
    row["mobile" if key[0] == "1" else "wifi"] = float(val)

rows = sorted(days.values(), key=lambda r: r["date"])
json.dump(rows, open(out, "w"))
print(f"{len(rows)} days, {rows[0]['date']} to {rows[-1]['date']} -> {out}")
