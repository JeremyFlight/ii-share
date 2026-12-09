# ii-share

A Titanium module for the system share sheet. It hands a file, such as a video, an image or a PDF, to whatever app
the user picks: WhatsApp, Mail, Messages, AirDrop, Drive and so on. The file goes straight from the device, so nothing
passes through the app's own server.

- One JavaScript API on iOS and Android
- Share a file under a friendlier name, without copying it
- A subject line and message for email
- Leave out Apple's own actions you don't want, such as Save Video or Print
- No dependencies: Android needs no AndroidX `FileProvider` or XML resources

The module id is `uk.co.rubiqa.share`. It's built and tested with Titanium SDK 14.0.1 (Xcode 27.2), and released
under the MIT licence.

## Installing

Download the iOS and Android zips from the latest [release](../../releases), unzip both into your Titanium project
folder (they unpack into `modules/`), and add the module to `tiapp.xml`:

```xml
<module version="1.0.1">uk.co.rubiqa.share</module>
```

Then:

```js
const share = require("uk.co.rubiqa.share");

share.share({
    path: file.nativePath,                          // the file to share
    fileName: "Fred Bloggs - Batting.mp4",          // the name it arrives with (optional)
    mimeType: "video/mp4",                          // optional: worked out from the extension
    title: "Share video",                           // Android: the chooser's heading
    subject: "CCoach video: Fred Bloggs",           // the subject line, for email
    text: "Recorded with CCoach.",                  // a short message (iOS: Mail and Messages only)
    exclude: ["saveVideo", "print", "copy"],        // iOS: Apple's own actions to leave out
}, (result) => {
    // result.success, and on iOS result.completed, result.cancelled and result.activity
});
```

### Options

- **`fileName`** is the name the file arrives with, and on iOS the name at the top of the share sheet. The file's own
  extension is added if the name doesn't end with it, and characters files can't have are left out. Nothing is
  copied: iOS shares a hard link (a second name for the same file) that's removed when the sheet closes, and Android
  just tells the receiving app the name.
- **`exclude`** (iOS) can name `saveVideo` (Save Video or Save Image, to Photos), `print`, `assignToContact`,
  `addToReadingList`, `copy`, `markup`, `books`, `airDrop`, `message` and `mail`. Other apps' share extensions, such
  as Save to Files, can't be removed: the user manages those with Edit Actions in the sheet. Android has no built-in
  actions to remove, so `exclude` is ignored there.
- On Android, the callback only says the chooser was shown: Android doesn't report what the user did with it.

## How it works

- **iOS:** a `UIActivityViewController`. On iPad it opens as a popover from the bottom middle of the screen.
- **Android:** an `ACTION_SEND` chooser. Other apps can't read an app's private files, so the file is handed over
  through the module's own content provider (`ShareFileProvider`) as a `content://` address. Only files the module
  has shared can be read, read-only, and only by the app the user picked.

## Building and releasing

```bash
cd ios && ti build -p ios --build-only
cd ../android && ti build -p android --build-only
```

Each build puts a zip in its `dist` folder.

For a new version, raise `version` in both `ios/manifest` and `android/manifest`, build both, commit, and tag the
release with the same version (`git tag v1.0.2`). Attach the two zips to the GitHub release for that tag, rather than
committing them: `dist` and `build` are in `.gitignore`.

## Licence

MIT: see [LICENSE](LICENSE). Issues and pull requests are welcome.
