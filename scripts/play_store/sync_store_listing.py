#!/usr/bin/env python3
"""
Direct Google Play Store Listing & Visual Assets Synchronizer (Android Publisher API v3).

Uploads for all 22 locales (or a filtered subset):
  - Title (<= 30 chars)
  - Short Description (<= 80 chars)
  - Full Description (<= 4000 chars)
  - 7 Phone Screenshots (1080x1920 PNG)
  - 1 Feature Graphic (1024x500 PNG)

Requires:
  - Service Account JSON via --service-account-file or env GOOGLE_PLAY_SERVICE_ACCOUNT_JSON
  - Service Account must have "Manage store presence" permission on com.shehabgo.speedinternet
  - pip install google-api-python-client google-auth

Usage:
  python scripts/play_store/sync_store_listing.py --dry-run
  python scripts/play_store/sync_store_listing.py --locales ar,en-US --upload-images
"""

import argparse
import json
import os
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LISTINGS_DIR = ROOT / "play_store" / "listings"
DEFAULT_ASSETS_DIR = ROOT / "build" / "play_store_assets"
PACKAGE_NAME = "com.shehabgo.speedinternet"


def validate_listing(data: dict, path: Path) -> list[str]:
    errs: list[str] = []
    title = data.get("title", "")
    short_desc = data.get("shortDescription", "")
    full_desc = data.get("fullDescription", "")
    whats_new = data.get("whatsNew", "")

    if not title or len(title) > 30:
        errs.append(f"{path.name}: title len={len(title)} (must be 1..30)")
    if not short_desc or len(short_desc) > 80:
        errs.append(f"{path.name}: shortDescription len={len(short_desc)} (must be 1..80)")
    if not full_desc or len(full_desc) > 4000:
        errs.append(f"{path.name}: fullDescription len={len(full_desc)} (must be 1..4000)")
    if whats_new and len(whats_new) > 500:
        errs.append(f"{path.name}: whatsNew len={len(whats_new)} (must be <= 500)")
    slides = data.get("slides", [])
    if len(slides) != 7:
        errs.append(f"{path.name}: expected 7 slides, got {len(slides)}")
    return errs


def load_credentials(sa_file: str | None):
    from google.oauth2 import service_account

    scopes = ["https://www.googleapis.com/auth/androidpublisher"]
    if sa_file:
        return service_account.Credentials.from_service_account_file(sa_file, scopes=scopes)
    raw = os.environ.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON", "").strip()
    if not raw:
        raise RuntimeError(
            "Missing service account credentials. Provide --service-account-file or GOOGLE_PLAY_SERVICE_ACCOUNT_JSON."
        )
    info = json.loads(raw)
    return service_account.Credentials.from_service_account_info(info, scopes=scopes)


def main() -> None:
    parser = argparse.ArgumentParser(description="Sync Speed Controller listings & images to Google Play.")
    parser.add_argument("--dry-run", action="store_true", help="Validate listings & assets without calling Play API.")
    parser.add_argument("--locales", default="", help="Comma-separated Play locales (empty = all 22).")
    parser.add_argument("--assets-dir", default=str(DEFAULT_ASSETS_DIR), help="Rendered PNG assets directory.")
    parser.add_argument("--upload-images", action="store_true", help="Also upload phoneScreenshots & featureGraphic.")
    parser.add_argument("--service-account-file", default=None, help="Optional path to Play Service Account JSON.")
    parser.add_argument("--export-whatsnew", action="store_true", help="Export distribution/whatsnew/whatsnew-<locale> files.")
    args = parser.parse_args()

    filter_set = {s.strip() for s in args.locales.split(",") if s.strip()} if args.locales else None
    listing_files = sorted(LISTINGS_DIR.glob("*.json"))
    listings = []
    all_errors: list[str] = []

    for lf in listing_files:
        data = json.loads(lf.read_text(encoding="utf-8"))
        locale = data["locale"]
        if filter_set and locale not in filter_set:
            continue
        all_errors.extend(validate_listing(data, lf))
        listings.append(data)

    if not listings:
        print("ERROR: No matching listing files found.", file=sys.stderr)
        sys.exit(1)

    if args.export_whatsnew:
        wn_dir = ROOT / "distribution" / "whatsnew"
        wn_dir.mkdir(parents=True, exist_ok=True)
        for item in listings:
            wn = item.get("whatsNew", "").strip()
            if wn:
                (wn_dir / f"whatsnew-{item['locale']}").write_text(wn + "\n", encoding="utf-8")
        print(f"Exported {len(listings)} localized whatsnew files to {wn_dir}")

    assets_dir = Path(args.assets_dir)
    if args.upload_images:
        for item in listings:
            loc = item["locale"]
            fg = assets_dir / loc / "featureGraphic.png"
            shots = sorted((assets_dir / loc / "phoneScreenshots").glob("*.png"))
            if not fg.is_file():
                all_errors.append(f"{loc}: missing {fg}")
            if len(shots) < 2 or len(shots) > 8:
                all_errors.append(f"{loc}: expected 2..8 phoneScreenshots, found {len(shots)}")

    if all_errors:
        print("VALIDATION FAILED:", file=sys.stderr)
        for e in all_errors:
            print(f"  - {e}", file=sys.stderr)
        sys.exit(1)

    print(f"Validation PASSED for {len(listings)} locales (upload_images={args.upload_images}).")
    if args.dry_run:
        for item in listings:
            print(
                f"  [DRY-RUN] {item['locale']:<6} | title({len(item['title']):2d}/30)='{item['title']}' | "
                f"short({len(item['shortDescription']):2d}/80) | full({len(item['fullDescription']):4d}/4000)"
            )
        return

    from googleapiclient.discovery import build
    from googleapiclient.http import MediaFileUpload

    creds = load_credentials(args.service_account_file)
    service = build("androidpublisher", "v3", credentials=creds, cache_discovery=False)

    edit = service.edits().insert(packageName=PACKAGE_NAME, body={}).execute()
    edit_id = edit["id"]
    print(f"Opened Google Play Edit ID: {edit_id}")

    try:
        for idx, item in enumerate(listings, 1):
            loc = item["locale"]
            body = {
                "language": loc,
                "title": item["title"],
                "shortDescription": item["shortDescription"],
                "fullDescription": item["fullDescription"],
            }
            service.edits().listings().update(
                packageName=PACKAGE_NAME,
                editId=edit_id,
                language=loc,
                body=body,
            ).execute()

            if args.upload_images:
                # Feature Graphic
                service.edits().images().deleteall(
                    packageName=PACKAGE_NAME,
                    editId=edit_id,
                    language=loc,
                    imageType="featureGraphic",
                ).execute()
                fg_path = assets_dir / loc / "featureGraphic.png"
                service.edits().images().upload(
                    packageName=PACKAGE_NAME,
                    editId=edit_id,
                    language=loc,
                    imageType="featureGraphic",
                    media_body=MediaFileUpload(str(fg_path), mimetype="image/png"),
                ).execute()

                # Phone Screenshots (ordered 01..07)
                service.edits().images().deleteall(
                    packageName=PACKAGE_NAME,
                    editId=edit_id,
                    language=loc,
                    imageType="phoneScreenshots",
                ).execute()
                for shot in sorted((assets_dir / loc / "phoneScreenshots").glob("*.png")):
                    service.edits().images().upload(
                        packageName=PACKAGE_NAME,
                        editId=edit_id,
                        language=loc,
                        imageType="phoneScreenshots",
                        media_body=MediaFileUpload(str(shot), mimetype="image/png"),
                    ).execute()
                    time.sleep(0.15)  # Gentle pacing for Google Play API quotas

            print(f"[{idx:02d}/{len(listings):02d}] Synced {loc} (images={args.upload_images})", flush=True)

        # Commit Edit (automatically falls back to changesNotSentForReview=True if Managed Publishing / review state requires it)
        from googleapiclient.errors import HttpError

        try:
            result = service.edits().commit(packageName=PACKAGE_NAME, editId=edit_id).execute()
        except HttpError as commit_err:
            err_text = str(commit_err)
            if "changesNotSentForReview" in err_text or commit_err.resp.status == 400:
                print("Retrying commit with changesNotSentForReview=True...")
                result = service.edits().commit(
                    packageName=PACKAGE_NAME,
                    editId=edit_id,
                    changesNotSentForReview=True,
                ).execute()
            else:
                raise
        print(f"SUCCESS! Committed Google Play Edit {result.get('id')} across {len(listings)} locales.")
    except Exception:
        print(f"Error occurred; deleting uncommitted edit {edit_id}...", file=sys.stderr)
        try:
            service.edits().delete(packageName=PACKAGE_NAME, editId=edit_id).execute()
        except Exception:
            pass
        raise


if __name__ == "__main__":
    main()
