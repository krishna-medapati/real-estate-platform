#!/usr/bin/env bash
# Portable demo data (macOS + Linux): 2 users, 5 listings, 1 visit, 1 inquiry.
# Safe to re-run: listings are only created if agent1 has none yet.
# Usage: bash deploy/seed.sh   (BASE defaults to http://localhost:8000)
set -u
BASE="${BASE:-http://localhost:8000}"
PASS="test1234"

get()  { python3 -c "import sys,json;d=json.load(sys.stdin);print(d.get('$1',''))"; }
post() { curl -s -X POST "$BASE$1" -H "Content-Type: application/json" ${3:+-H "Authorization: Bearer $3"} -d "$2"; }
future() { python3 -c "import datetime;print(datetime.date.today()+datetime.timedelta(days=$1))"; }

post /api/auth/register "{\"username\":\"agent1\",\"password\":\"$PASS\",\"role\":\"AGENT\"}" > /dev/null
post /api/auth/register "{\"username\":\"client1\",\"password\":\"$PASS\",\"role\":\"CLIENT\"}" > /dev/null
A=$(post /api/auth/login "{\"username\":\"agent1\",\"password\":\"$PASS\"}" | get token)
C=$(post /api/auth/login "{\"username\":\"client1\",\"password\":\"$PASS\"}" | get token)
if [ -z "$A" ] || [ -z "$C" ]; then echo "Login failed. Is the gateway up on $BASE?"; exit 1; fi

COUNT=$(curl -s "$BASE/api/properties" -H "Authorization: Bearer $A" | python3 -c "import sys,json;print(len(json.load(sys.stdin)))")
if [ "$COUNT" = "0" ]; then
  post /api/properties '{"location":"7 Jubilee Hills, Hyderabad","price":890000,"type":"Residential"}' "$A" > /dev/null
  post /api/properties '{"location":"221 Gachibowli Tech Park, Hyderabad","price":1200000,"type":"Commercial"}' "$A" > /dev/null
  post /api/properties '{"location":"55 Kondapur Main Road, Hyderabad","price":320000,"type":"Residential"}' "$A" > /dev/null
  post /api/properties '{"location":"9 HITEC City, Hyderabad","price":750000,"type":"Commercial"}' "$A" > /dev/null
  post /api/properties '{"location":"14 Financial District, Hyderabad","price":1450000,"type":"Commercial"}' "$A" > /dev/null
  echo "Created 5 listings."
else
  echo "Listings already exist ($COUNT), skipping."
fi

P1=$(curl -s "$BASE/api/properties" -H "Authorization: Bearer $A" | python3 -c "import sys,json;print(json.load(sys.stdin)[0]['propertyId'])")
V=$(post /api/visits "{\"propertyId\":$P1,\"visitDate\":\"$(future 3)T11:30:00\"}" "$C")
I=$(post /api/inquiries "{\"propertyId\":$P1,\"message\":\"Does this come with reserved parking?\"}" "$C")
echo "Visit:   $V" | cut -c1-120
echo "Inquiry: $I" | cut -c1-120
echo "Done. Sign in as agent1 or client1, password $PASS"
