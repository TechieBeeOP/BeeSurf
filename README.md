name: Release

on:
  workflow_dispatch:
    inputs:
      bump:
        description: 'ভার্সন বাড়ানোর ধরন'
        type: choice
        options: [patch, minor, major]
        default: patch

permissions:
  contents: write

concurrency:
  group: release
  cancel-in-progress: false

jobs:
  release:
    runs-on: ubuntu-latest
    timeout-minutes: 45
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4
        with:
          fetch-depth: 0

      - name: Check required secrets
        env:
          GEMINI_API_KEY: ${{ secrets.GEMINI_API_KEY }}
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          MISSING=0
          for VAR in GEMINI_API_KEY KEYSTORE_BASE64 STORE_PASSWORD KEY_PASSWORD; do
            if [ -z "${!VAR}" ]; then
              echo "::error::Secret '$VAR' খালি বা যোগ করা নেই। Settings → Secrets and variables → Actions-এ যোগ করুন।"
              MISSING=1
            fi
          done
          exit $MISSING

      - name: Setup Java
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: 9.3.1

      - name: Calculate next version
        id: version
        env:
          BUMP: ${{ inputs.bump }}
        run: |
          LATEST=$(git tag -l 'v[0-9]*.[0-9]*.[0-9]*' --sort=-v:refname | head -n1)
          if [ -z "$LATEST" ]; then
            NEW="1.1.0"
          else
            IFS='.' read -r MAJ MIN PAT <<< "${LATEST#v}"
            case "$BUMP" in
              major) MAJ=$((MAJ+1)); MIN=0; PAT=0 ;;
              minor) MIN=$((MIN+1)); PAT=0 ;;
              *)     PAT=$((PAT+1)) ;;
            esac
            NEW="$MAJ.$MIN.$PAT"
          fi

          CODE=$(grep -oP 'versionCode = \K[0-9]+' app/build.gradle.kts | head -n1)
          NEW_CODE=$((CODE+1))

          echo "version=$NEW" >> "$GITHUB_OUTPUT"
          echo "tag=v$NEW" >> "$GITHUB_OUTPUT"
          echo "versionCode=$NEW_CODE" >> "$GITHUB_OUTPUT"
          echo "পরবর্তী ভার্সন: v$NEW, versionCode: $NEW_CODE (আগের ট্যাগ: ${LATEST:-নেই})"

      - name: Update app version in build.gradle.kts
        run: |
          sed -i -E "s/versionCode = [0-9]+/versionCode = ${{ steps.version.outputs.versionCode }}/" app/build.gradle.kts
          sed -i -E "s/versionName = \"[^\"]*\"/versionName = \"${{ steps.version.outputs.version }}\"/" app/build.gradle.kts

      - name: Apply logo to app icons
        run: |
          python3 - <<'PY'
          from pathlib import Path
          from PIL import Image

          src = next((Path(p) for p in ["logo.jpg", "logo.jpeg", "logo.png"] if Path(p).is_file()), None)
          if src is None:
              raise SystemExit("::error::Root folder-এ 'logo.jpg' বা 'logo.png' পাওয়া যায়নি।")

          print(f"Using icon source: {src}")
          res = Path("app/src/main/res")
          img = Image.open(src).convert("RGBA")

          (res / "drawable").mkdir(parents=True, exist_ok=True)
          img.save(res / "drawable/ic_beesurf_launcher_logo.png", "PNG")

          sizes = {
              "mipmap-mdpi": 48,
              "mipmap-hdpi": 72,
              "mipmap-xhdpi": 96,
              "mipmap-xxhdpi": 144,
              "mipmap-xxxhdpi": 192,
          }

          for folder, px in sizes.items():
              out_dir = res / folder
              out_dir.mkdir(parents=True, exist_ok=True)
              resized = img.resize((px, px), Image.Resampling.LANCZOS)
              resized.save(out_dir / "ic_launcher.png", "PNG")
              resized.save(out_dir / "ic_launcher_round.png", "PNG")
          PY

      - name: Create .env file
        env:
          GEMINI_API_KEY: ${{ secrets.GEMINI_API_KEY }}
        run: echo "GEMINI_API_KEY=${GEMINI_API_KEY}" > .env

      - name: Restore signing keystore
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
        run: echo "$KEYSTORE_BASE64" | base64 -d > my-upload-key.jks

      - name: Build release APK
        env:
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: gradle :app:assembleRelease --no-daemon

      - name: Rename APK
        run: |
          mv app/build/outputs/apk/release/app-release.apk \
            "app/build/outputs/apk/release/BeeSurf-${{ steps.version.outputs.tag }}.apk"

      - name: Commit and push version bump and icons
        run: |
          git config user.name "github-actions[bot]"
          git config user.email "github-actions[bot]@users.noreply.github.com"
          git add app/build.gradle.kts app/src/main/res/mipmap-* app/src/main/res/drawable/ic_beesurf_launcher_logo.png
          if ! git diff --cached --quiet; then
            git commit -m "chore(release): ${{ steps.version.outputs.tag }} [skip ci]"
            for i in 1 2 3; do
              git pull --rebase origin main && git push origin HEAD:main && break
              echo "পুশ ব্যর্থ, আবার চেষ্টা হচ্ছে ($i/3)..."
              sleep 5
            done
          fi
          git log -1 --oneline

      - name: Create GitHub Release with APK
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          gh release create "${{ steps.version.outputs.tag }}" \
            "app/build/outputs/apk/release/BeeSurf-${{ steps.version.outputs.tag }}.apk" \
            --target "$(git rev-parse HEAD)" \
            --title "BeeSurf ${{ steps.version.outputs.tag }}" \
            --generate-notes
