"""Check the app through the frontend proxy using a fresh demo database."""
import datetime as dt
import http.cookiejar
import json
import urllib.request
import urllib.error
from zoneinfo import ZoneInfo

BASE = "http://127.0.0.1:4200"


class Client:
    def __init__(self):
        self.cookies = http.cookiejar.CookieJar()
        self.http = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))

    def request(self, path, method="GET", body=None, status=200):
        headers = {}
        if method != "GET":
            self.request("/api/auth/csrf", status=204)
            headers["X-XSRF-TOKEN"] = next(c.value for c in self.cookies if c.name == "XSRF-TOKEN")
            headers["Content-Type"] = "application/json"
        request = urllib.request.Request(
            BASE + path, json.dumps(body).encode() if body is not None else None,
            headers, method=method
        )
        try:
            response = self.http.open(request, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            data = response.read()
            assert response.status == status, (path, response.status, data[:300])
            return json.loads(data) if data and "application/json" in response.headers.get("Content-Type", "") else data

    def login(self, role, password):
        return self.request("/api/auth/login", "POST", {
            "email": role + "@example.test", "password": password
        })


visitor = Client()
assert b"<app-root>" in visitor.request("/")
assert b"<app-root>" in visitor.request("/me/profile")
initial_hikes = visitor.request("/api/hikes")
assert len(initial_hikes) == 2
assert all(hike["status"] == "OPEN" and hike["organizerName"] == "Demo Organizer" for hike in initial_hikes)
visitor.request("/api/trails", status=401)
visitor.request("/api/auth/me", status=401)
organizer = Client()
assert "ORGANIZER" in organizer.login("organizer", "CairnDemoOrganizer26!")["roles"]
trails = organizer.request("/api/trails")
assert len(trails) >= 669
assert len({trail["trailId"] for trail in trails}) == len(trails)
assert len(organizer.request("/api/hikes/manage")) == 2
now = dt.datetime.now(ZoneInfo("America/Toronto"))
tomorrow = now.date() + dt.timedelta(days=1)
start = dt.datetime.combine(tomorrow, dt.time(12))
deadline = min(now.replace(tzinfo=None) + dt.timedelta(hours=1), start - dt.timedelta(hours=1))
hike = organizer.request("/api/hikes", "POST", {
    "title": "Compose test hike", "description": "Fictional demo hike",
    "trailId": "ncc-3", "startsAt": start.isoformat(timespec="seconds"),
    "expectedDurationMinutes": 90, "registrationDeadline": deadline.isoformat(timespec="seconds"),
    "capacity": 2
}, status=201)
assert any(h["hikeId"] == hike["hikeId"] for h in visitor.request("/api/hikes"))
hiker = Client()
assert "HIKER" in hiker.login("hiker", "CairnDemoHiker26!")["roles"]
assert len(hiker.request("/api/trails")) == len(trails)
hiker.request("/api/hikes/manage", status=403)
registration = hiker.request(f"/api/hikes/{hike['hikeId']}/registrations", "POST", {}, status=201)
assert registration["status"] == "CONFIRMED"
assert any(r["registrationId"] == registration["registrationId"] for r in hiker.request("/api/me/registrations"))
admin = Client()
assert "ADMIN" in admin.login("admin", "CairnDemoAdmin26!")["roles"]
assert len(admin.request("/api/trails")) == len(trails)
assert len(admin.request("/api/admin/hikers")) == 2
report = admin.request("/api/admin/reports/trail-usage", "POST", {
    "trailId": "ncc-3", "from": tomorrow.isoformat(), "to": tomorrow.isoformat()
}, status=201)
assert report["hikeCount"] == 1 and report["participantCount"] == 1
summary = admin.request("/api/admin/demo/send-reminders", "POST", {})
assert summary == {"sent": 1, "queued": 0}
closed = admin.request("/api/admin/demo/close-hikes", "POST", {
    "now": (deadline.replace(tzinfo=ZoneInfo("America/Toronto")) + dt.timedelta(minutes=1)).isoformat()
})
assert hike["hikeId"] in closed["closedHikeIds"]
hiker.request("/api/auth/logout", "POST", {}, status=204)
hiker.request("/api/auth/me", status=401)
print("Frontend proxy, SPA routes, login, hike creation, registration, report, reminders, closure and logout passed.")
