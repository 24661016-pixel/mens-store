#!/usr/bin/env python3
"""Reversibly disable ONLY untouched MENS STORE guest-tracking add-on files.

This does not modify MySQL or any previous shipping, loyalty, ordering, or
security code. It never overwrites a customized Java/HTML/JS file.

Usage:
  python3 mens-restore-last-update.py /workspaces/mens-store/mens-store --check
  python3 mens-restore-last-update.py /workspaces/mens-store/mens-store --recover
  python3 mens-restore-last-update.py /workspaces/mens-store/mens-store --restore /home/USER/mens-site-recovery-...
"""
from __future__ import annotations

import hashlib
import shutil
import sys
import tempfile
from pathlib import Path

SHA256 = {
    "src/main/java/com/example/mens_store/config/MensInternalTrackingScheduler.java": "46361eccfcf8ce48dc58ae8def9615401d490c2943537ada13dad76e7049556a",
    "src/main/java/com/example/mens_store/config/MensInternalTrackingSchema.java": "5bb52df29fc3045084c199024c6641f16b6ddd32e8e06d780a722d0e1deb99d9",
    "src/main/java/com/example/mens_store/controller/MensGuestOrderLookupController.java": "0ded75cdfefa8029243360e366638f4ad24a538f8cf9de77b5758c963eb628de",
    "src/main/java/com/example/mens_store/controller/MensInternalTrackingAdminController.java": "03407d72ed775dfdb8b51430cff25eae2ca4f6884688d2d8102804e45e21c56d",
    "src/main/java/com/example/mens_store/service/MensInternalTrackingService.java": "6f2e89bda03c6f229de64a40afb93a2898c28aad267908d87ec84d2e6f45f290",
    "src/main/resources/static/assets/js/mens-internal-tracking.js": "ec1bc490fa4b4520135355296f3fe667a7223b30ee897ef1b177cfdd36a5692b",
    "src/main/resources/templates/mens/guest-order-lookup.html": "b45a500e900c61f109e313930a5bc3e3d84582d9607f85394129a1b51172a13f",
}
CLASSNAMES = (
    "MensInternalTrackingScheduler", "MensInternalTrackingSchema",
    "MensGuestOrderLookupController", "MensInternalTrackingAdminController",
    "MensInternalTrackingService",
)


def hash_file(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def guarded_status(project: Path) -> tuple[list[str], list[str]]:
    present, unsafe = [], []
    for name, digest in SHA256.items():
        path = project / name
        if not path.exists():
            continue
        if not path.is_file() or hash_file(path) != digest:
            unsafe.append(name)
        else:
            present.append(name)
    # Avoid removing classes that other custom code now depends on.
    parent = project / "src/main/java"
    if parent.exists() and present:
        owned = {project / rel for rel in SHA256}
        for candidate in parent.rglob("*.java"):
            if candidate in owned:
                continue
            contents = candidate.read_text(encoding="utf-8", errors="replace")
            if any(c in contents for c in CLASSNAMES):
                unsafe.append("Reference from another Java class: " + str(candidate.relative_to(project)))
    return present, unsafe


def restore_files(project: Path, backup: Path) -> None:
    if not backup.is_dir() or not (backup / "RECOVERY_MARKER.txt").is_file():
        raise RuntimeError("Backup folder is not a verified MENS STORE recovery folder")
    pending = []
    for relative, digest in SHA256.items():
        src = backup / relative
        dest = project / relative
        if not src.exists():
            continue
        if not src.is_file() or hash_file(src) != digest:
            raise RuntimeError("Backup was changed; refusing to restore: " + relative)
        if dest.exists() and (not dest.is_file() or hash_file(dest) != digest):
            raise RuntimeError("A modified target already exists: " + relative)
        if not dest.exists():
            pending.append((src, dest))
    for src, dest in pending:
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dest)
        print("RESTORED:", dest.relative_to(project))
    print("No MySQL tables or order data were changed.")


def main() -> None:
    if len(sys.argv) < 3 or sys.argv[2] not in ("--check", "--recover", "--restore"):
        raise RuntimeError("Usage: script.py <MENS-STORE-APP> --check|--recover|--restore [backup-folder]")
    project = Path(sys.argv[1]).resolve()
    mode = sys.argv[2]
    if not (project / "pom.xml").is_file():
        raise RuntimeError("Wrong application directory: pom.xml not found")
    if mode == "--restore":
        if len(sys.argv) != 4:
            raise RuntimeError("--restore requires an absolute backup folder")
        restore_files(project, Path(sys.argv[3]).resolve())
        return
    present, unsafe = guarded_status(project)
    print("LATEST ADD-ON FILES PRESENT:", len(present))
    for rel in present:
        print("  FOUND:", rel)
    for rel in unsafe:
        print("  CHANGED OR DEPENDED ON:", rel)
    if unsafe:
        raise RuntimeError("STOPPED: existing custom code may be lost or broken; nothing was changed")
    if mode == "--check":
        print("CHECK COMPLETE. No files were changed.")
        return
    if not present:
        print("Nothing to roll back. Investigate Docker and Spring Boot logs instead.")
        return
    backup = Path(tempfile.mkdtemp(prefix="mens-site-recovery-", dir=Path.home()))
    (backup / "RECOVERY_MARKER.txt").write_text(
        "Reversible backup of 7 files added by MENS STORE guest tracking add-on.\n"
        "Restoring this backup reenables add-on code but does not deploy the website.\n",
        encoding="utf-8",
    )
    moved: list[tuple[Path, Path]] = []
    try:
        for rel in present:
            src = project / rel
            dest = backup / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.move(str(src), str(dest))
            moved.append((src, dest))
    except Exception:
        for src, dest in reversed(moved):
            src.parent.mkdir(parents=True, exist_ok=True)
            shutil.move(str(dest), str(src))
        raise
    print("DISABLED NEW ADD-ON MODULE FILES:", len(moved))
    print("BACKUP (RESTORABLE):", backup)
    print("No existing order, loyalty, MySQL or security files were changed.")
    print("Previously inserted HTML links may remain; remove/restore them only after the website is running.")
    print("NEXT: mvn -DskipTests compile; if BUILD SUCCESS then docker compose up -d --build web")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("ERROR:", exc, file=sys.stderr)
        sys.exit(1)