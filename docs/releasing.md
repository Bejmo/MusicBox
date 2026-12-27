# Releasing

| Branch | Use |
| --- | --- |
| `dev` | Daily work |
| `main` | What is published, or about to be |

## Try a change

`.\gradlew.bat installDebug` installs MusicBox Dev on the connected phone. It is a different app (`com.musicbox.app.dev`, brown icon) with its own library, so the real one is not touched.

## Publish a version

Each change that users notice is written in `CHANGELOG.md`, in English, under `## NEXT VERSION` at the top. Before publishing, replace that heading with the version and the date, like `## 1.2.0 - 2027-01-15`, and commit it in `dev`. That section becomes the text of the release. To see it:

```powershell
& "C:\Program Files\Git\bin\bash.exe" .github/release_notes.sh v1.2.0
```

Then:

```powershell
git switch main
git merge --ff-only dev
git tag v1.1.0
git push origin main v1.1.0
git switch dev
```

The tag starts `.github/workflows/release.yml`, which stops if `CHANGELOG.md` has no section for the version, runs the tests, builds and signs the APK, and creates the release. If it fails, nothing is published: fix it and use a new tag. The version always goes up, or phones will not see it as new.

## Once, before the first version

1. Back up `~/.android/debug.keystore` outside this computer. Every version is signed with it. Without it, users would have to uninstall MusicBox and lose their songs.
2. Copy it as text and save it on GitHub, in Settings > Secrets and variables > Actions, as `SIGNING_KEYSTORE_BASE64`:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\.android\debug.keystore")) | Set-Clipboard
   ```

3. Make the repository public, in Settings > General > Danger Zone. While it is private nobody else can download the APK, and the app cannot find updates.
