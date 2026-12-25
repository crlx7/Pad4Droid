"""Generate the optional least-privilege manifest; standard detection uses UsageStats only."""
import sys
import xml.etree.ElementTree as ET
ns = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", ns)
name = "{"+ns+"}name"
tree = ET.parse(sys.argv[1])
root = tree.getroot()
for permission in list(root.findall("uses-permission")):
    if permission.get(name) == "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS":
        root.remove(permission)
application = root.find("application")
for service in list(application.findall("service")):
    if service.get(name) == ".AppWindowService":
        application.remove(service)
tree.write(sys.argv[2], encoding="utf-8", xml_declaration=True)
