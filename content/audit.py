"""Stricter editorial audit for a curated collection. Standard feeds may omit learning."""
import json
from collections import Counter, defaultdict
from pathlib import Path
import sys
if __package__:
    from .metadata import key, metadata
    from .validate import validate
else:
    from metadata import key, metadata
    from validate import validate


def audit(path):
    validate(path)
    cards = json.loads(Path(path).read_bytes())["articles"]
    teaches, uses, tags = defaultdict(set), defaultdict(set), defaultdict(set)
    levels, skills = Counter(), Counter()
    spellings, titles = {}, {}
    aliases = set()
    for c in cards:
        uid = c["id"]
        clean = metadata(c)
        if "learning" not in clean or not 4 <= len(clean["tags"]) <= 6 or clean["tags"] != c["tags"]:
            raise ValueError(f"{uid}: add learning and four to six distinct, normalized tags")
        if key(c["title"]) in titles:
            raise ValueError(f"{uid}: same title as {titles[key(c['title'])]}")
        titles[key(c["title"])] = uid
        learn = clean["learning"]
        if not learn["aliases"] or c["learning"] != learn:
            raise ValueError(f"{uid}: check label spelling and add at least one search alias")
        if c["topic"] == "RF" and learn["level"] < 3:
            raise ValueError(f"{uid}: review RF prerequisites and audience")
        for group, values in ((tags, c["tags"]), (teaches, learn["concepts"]), (uses, learn["prerequisites"])):
            for label in values:
                if label != spellings.setdefault(key(label), label):
                    raise ValueError(f"{uid}: inconsistent spelling of {label}")
                group[key(label)].add(uid)
        levels[learn["level"]] += 1
        skills[learn["skill"]] += 1
        aliases.update(map(key, learn["aliases"]))

    edges = [(source, dest, spellings[k]) for k in sorted(teaches.keys() & uses.keys())
             for source in sorted(teaches[k]) for dest in sorted(uses[k])]
    isolated = [a["id"] for a in cards if not any(len(tags[key(t)]) > 1 for t in a["tags"])]
    # Kahn's algorithm handles long chains without Python's recursion limit.
    parents = {a["id"]: set() for a in cards}
    children = defaultdict(set)
    for source, dest, _ in edges:
        parents[dest].add(source)
        children[source].add(dest)
    frontier = [i for i in parents if not parents[i]]
    while frontier:
        parent = frontier.pop()
        for child in children[parent]:
            parents[child].remove(parent)
            if not parents[child]:
                frontier.append(child)
    cycle = sorted(i for i, deps in parents.items() if deps)
    if cycle:
        raise ValueError(f"Check circular prerequisites for {cycle}")
    print("Articles",len(cards),"levels",dict(levels),"skills",dict(skills))
    print("Unique tags",len(tags),"cross-card tags",sum(len(ids)>1 for ids in tags.values()),
          "concepts",len(teaches),"aliases",len(aliases))
    print("Cards with no shared tag",isolated)
    print("Prerequisites taught in this collection",len(edges))
    for source, dest, term in edges:
        print(f"  {source} -> {dest} ({term})")
    return edges


if __name__ == "__main__":
    audit(Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).with_name("feed.json"))
