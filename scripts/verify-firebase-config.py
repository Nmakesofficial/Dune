#!/usr/bin/env python3
"""Offline check of google-services.json against the app config. Usage: python3 scripts/verify-firebase-config.py [path]"""
import json, re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
gs_path = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else root / "app/google-services.json"
gradle = (root / "app/build.gradle.kts").read_text()
xml = (root / "app/src/main/res/values/firebase_applet_config.xml").read_text()
app_id = re.search(r'applicationId = "([^"]+)"', gradle).group(1)
errs, warns = [], []
if not gs_path.exists():
    sys.exit(f"FAIL: {gs_path} not found")
d = json.loads(gs_path.read_text())
pkgs = [c["client_info"]["android_client_info"]["package_name"] for c in d["client"]]
if app_id not in pkgs:
    errs.append(f"package mismatch: applicationId={app_id}, google-services.json has {pkgs} (case-sensitive)")
oauth = [o for c in d["client"] if c["client_info"]["android_client_info"]["package_name"] == app_id for o in c.get("oauth_client", [])]
if not any(o.get("client_type") == 1 for o in oauth):
    errs.append("no Android OAuth client (type 1): add SHA-1/SHA-256 of debug+release keys in Firebase console, then re-download")
if not any(o.get("client_type") == 3 for o in oauth):
    errs.append("no Web OAuth client (type 3): enable Google sign-in provider")
db = re.search(r'firestore_database_id[^>]*>([^<]+)<', xml).group(1)
pid = d["project_info"]["project_id"]
warns.append(f"project_id={pid}; confirm Firestore database '{db}' exists in THIS project (Console > Firestore > Databases)")
warns.append(f"confirm Play Integrity is registered in Console > App Check > {app_id}")
for w in warns: print("CHECK:", w)
for e in errs: print("FAIL:", e)
sys.exit(1 if errs else 0)
