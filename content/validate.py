"""Offline release check for a feed file or the bundled collection."""
from pathlib import Path
from urllib.parse import urlsplit
import json
import re
import sys

def unique(pairs):
    out = {}
    for key, value in pairs:
        if key in out:
            raise ValueError(f"Duplicated JSON field: {key}")
        out[key] = value
    return out

def validate(path):
    raw = Path(path).read_bytes()
    if len(raw) > 4*1024*1024:
        raise ValueError("File exceeds 4 MiB")
    obj = json.loads(raw.decode("utf-8"), object_pairs_hook=unique)
    if type(obj.get("version")) != int or obj["version"] != 1:
        raise ValueError("Expected integer version 1")
    rows = obj["articles"]
    if not isinstance(rows, list) or not 1 <= len(rows) <= 1000:
        raise ValueError("Expected 1 to 1000 articles")
    ids, topics, refs = set(), set(), set()
    for i, card in enumerate(rows,1):
        def field(o,k,n):
            v = o.get(k)
            if not isinstance(v,str) or not v.strip() or "\0" in v or len(v.encode("utf-16-le"))>n*2:
                raise ValueError(f"Article {i}: expected a nonempty string for {k} (limit {n})")
            return v
        key = field(card,"id",96)
        if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}",key) or key in ids:
            raise ValueError(f"Article {i}: invalid or repeated id")
        ids.add(key)
        for k,n in dict(topic=64,title=200,summary=800,body=12000,question=600,answer=2000).items():
            field(card,k,n)
        topics.add(card["topic"])
        tags = card.get("tags", [])
        if not isinstance(tags,list) or len(tags)>12 or not all(isinstance(t,str) and
                1 <= len(t.strip()) <= 48 and t.isprintable() for t in tags):
            raise ValueError(f"{key}: expected up to twelve short plain-text tags")
        sources = card["sources"]
        if not isinstance(sources,list) or not 1 <= len(sources) <= 5:
            raise ValueError(f"{key}: expected one to five sources")
        for source in sources:
            field(source,"title",300)
            url = field(source,"url",2048)
            u = urlsplit(url)
            if (u.scheme!="https" or not u.hostname or not u.hostname.isascii() or u.username is not None
                or u.port == 0 or re.search(r"[\s\\\x00-\x1f\x7f<>\"{}|^\x60]|%(?![0-9a-fA-F]{2})",url)):
                raise ValueError(f"{key}: invalid HTTPS source")
            refs.add(url)
    return f"{len(ids)} articles, {len(topics)} topics, {len(refs)} unique sources, {len(raw)} bytes"

if __name__=="__main__":
    try:
        print(validate(Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).with_name("feed.json")))
    except (ValueError, KeyError, TypeError, AttributeError, OSError) as exc:
        sys.exit(f"Invalid feed: {exc}")
