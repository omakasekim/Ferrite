#!/usr/bin/env python3
"""Facts about how trains run that a map of the tracks does not hold. build_network.py applies them, and running this
file on a finished network.json brings an older one up to date. Doing it twice changes nothing more.

usage: network_corrections.py NETWORK_JSON
"""
import json
import sys
from collections import defaultdict, deque

# No train runs straight through from one neighbour to the other here, so riders change: (line, from, junction, to).
BREAKS = [
    ("S1", "가산디지털단지", "구로", "구일"),
    ("S1", "석수", "금천구청", "광명"),
    ("S1", "세마", "병점", "서동탄"),
    ("S2", "용답", "성수", "건대입구"),
    ("S2", "용답", "성수", "뚝섬"),
    ("S2", "도림천", "신도림", "문래"),
    ("S2", "도림천", "신도림", "대림"),
    ("S5", "둔촌동", "강동", "길동"),
    ("S6", "구산", "응암", "역촌"),
    ("GJ", "신촌", "가좌", "홍대입구"),
    ("GJ", "파주", "문산", "운천"),
    ("GC", "중랑", "상봉", "광운대"),
]

# Only a few trains a day, or about one an hour, call at these stations of these lines.
RARE = {
    "GJ": ["운천", "임진강", "신촌", "서울역"],
    "GC": ["광운대"],
    "GO": ["대곡", "원릉", "일영", "장흥", "송추", "의정부"],
}

# Journey times from public announcements and press reports, in minutes: (line, from, to, minutes). The distance formula
# in build_network.py suits ordinary metro lines, and was far too quick for these.
PUBLISHED_MINUTES = [
    ("AR", "서울역", "인천공항2터미널", 66),
    ("GA", "수서", "구성", 14),
    ("GA", "구성", "동탄", 6),
    ("GA", "서울역", "대곡", 12),
    ("GA", "대곡", "킨텍스", 5),
    ("SN", "신사", "광교", 42),
    ("DK", "구미", "서대구", 37),
    ("DK", "동대구", "경산", 11),
    ("GO", "대곡", "의정부", 50),
]


def correct(network):
    names = {s["id"]: s["name"] for s in network["stations"]}
    lines = {line["id"]: line for line in network["lines"]}
    members = {i: {names[s]: s for e in line["edges"] for s in e[:2]} for i, line in lines.items()}

    for line in network["lines"]:
        line.pop("breaks", None)
        line.pop("rare", None)
    for line_id, a, junction, b in BREAKS:
        ids = [members[line_id][n] for n in (a, junction, b)]
        near = {frozenset(e[:2]) for e in lines[line_id]["edges"]}
        assert frozenset(ids[:2]) in near and frozenset(ids[1:]) in near, (line_id, a, junction, b)
        lines[line_id].setdefault("breaks", []).append(ids)
    for line_id, stations in RARE.items():
        lines[line_id]["rare"] = [members[line_id][n] for n in stations]

    for line_id, a, b, minutes in PUBLISHED_MINUTES:
        path = edges_between(lines[line_id]["edges"], members[line_id][a], members[line_id][b])
        total = sum(e[2] for e in path)
        target = minutes * 60
        if total == target:
            continue
        done = shown = 0
        for e in path:
            done += e[2]
            reached = round(done * target / total)
            e[2] = reached - shown
            shown = reached
    return network


def edges_between(edges, start, goal):
    around = defaultdict(list)
    for e in edges:
        around[e[0]].append((e[1], e))
        around[e[1]].append((e[0], e))
    came = {start: None}
    queue = deque([start])
    while queue:
        at = queue.popleft()
        for to, e in around[at]:
            if to not in came:
                came[to] = (at, e)
                queue.append(to)
    path = []
    while came[goal]:
        goal, e = came[goal]
        path.append(e)
    return path[::-1]


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8") as f:
        data = correct(json.load(f))
    with open(sys.argv[1], "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
