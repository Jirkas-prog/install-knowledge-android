"""Build the three sample sections and their combined feed from the bundled starter.

Run python content/sections.py to check the checked-in copies, or add --write
to regenerate them. With --output DIR, --write only creates missing files.
"""
import argparse
import json
from pathlib import Path
import stat
import sys
import tempfile

if __package__:
    from .validate import validate
else:
    from validate import validate


CONTENT = Path(__file__).resolve().parent
TOPICS = {"kuriozity": "Kuriozity", "ze-zivota": "Ze života", "vztahy": "Vztahy"}


def regular_target(path):
    """Reject symlinks, Windows junctions and special files before reading or writing."""
    for part in (*reversed(path.parents), path):
        try:
            info = part.lstat()
        except FileNotFoundError:
            return False
        if stat.S_ISLNK(info.st_mode) or (
            getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT
        ):
            raise ValueError(f"Redirected path: {part}")
        if part == path:
            if not stat.S_ISREG(info.st_mode):
                raise ValueError(f"Expected a regular file: {part}")
        elif not stat.S_ISDIR(info.st_mode):
            raise ValueError(f"Expected a directory: {part}")
    return True


def samples():
    source = CONTENT / "feed.json"
    regular_target(source)
    validate(source)
    cards = json.loads(source.read_bytes())["articles"]
    groups = {}
    for folder, topic in TOPICS.items():
        subset = [card for card in cards if card["topic"] == topic]
        if len(subset) != 3:
            raise ValueError(f"Expected 3 cards for {folder}, found {len(subset)}")
        groups[folder] = subset
    # Keep the original interleaving, IDs, sources and all optional metadata.
    groups["spolecne"] = [card for card in cards if card["topic"] in TOPICS.values()]
    return groups


def write_feed(path, data, custom):
    path.parent.mkdir(parents=True, exist_ok=True)
    regular_target(path)
    if custom:
        # Exclusive creation also protects files added after the initial checks.
        with path.open("xb") as file:
            file.write(data)
        return
    file = tempfile.NamedTemporaryFile(dir=path.parent, delete=False)
    temporary = Path(file.name)
    try:
        with file:
            file.write(data)
        validate(temporary)
        temporary.replace(path)
    finally:
        temporary.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description="Check or generate the four standalone sample feeds.")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check", action="store_true", help="check for missing or stale files (default)")
    mode.add_argument("--write", action="store_true", help="generate the sample feeds")
    parser.add_argument("--output", type=Path, metavar="DIR",
                        help="use DIR instead of content/sections and never overwrite different files there")
    args = parser.parse_args()
    custom = args.output is not None
    root = args.output.absolute() if custom else CONTENT / "sections"
    pending = {}
    for folder, cards in samples().items():
        target = root / folder / "feed.json"
        data = (json.dumps({"version": 1, "articles": cards}, indent=2, ensure_ascii=False,
                           allow_nan=False) + "\n").encode("utf-8")
        if len(data) > 4 * 1024 * 1024:
            raise ValueError(f"Generated feed exceeds 4 MiB: {folder}")
        if regular_target(target):
            if (target.stat().st_size <= 4 * 1024 * 1024
                    and target.read_bytes().replace(b"\r\n", b"\n") == data):
                validate(target)
                continue
            if custom and args.write:
                raise ValueError(f"Refusing to overwrite an existing export: {target}")
        pending[target] = data
    # Check every destination before creating even the first directory.
    if pending and not args.write:
        raise ValueError("Missing or stale feeds: " + ", ".join(str(p) for p in pending))
    for target, data in pending.items():
        write_feed(target, data, custom)
        validate(target)
    print(f"Verified 4 sample feeds (3 + 3 + 3 cards and 9 combined), wrote {len(pending)}.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError, AttributeError, RecursionError) as error:
        sys.exit(f"Section check failed: {error}")
