Bookkeeper app icon

Source: bookkeeper-icon.svg. Everything else is generated from it, including the
icons inside mobile/android and mobile/ios. After editing the SVG, run:

  node assets/generate-icons.mjs

It needs Node 22.2+ and Chrome. Keep the SVG to one background <rect> and plain
<path> elements: the Android adaptive icon is built from those same paths.

Web: bookkeeper-icon.svg or bookkeeper-32.png as favicon, apple-touch-icon.png
for iOS home screens, and site.webmanifest with the files it references.
