InkForge Native Android v0.5 UI Parity Recovery
=============================================

Open this folder directly in Android Studio and let Gradle sync.

Build APK:
  Build > Build Bundle(s) / APK(s) > Build APK(s)

This is a native Android project, not a Capacitor/WebView wrapper.
It uses Java, native Android Canvas, MotionEvent stylus input, Android PDF generation/import rendering,
ML Kit OCR, MediaRecorder audio capture, and Android Storage Access Framework.

What changed in v0.5:
  - Removed the forced landscape-only setting from AndroidManifest.xml.
  - The app can now rotate normally and should work in portrait and landscape.
  - Rebuilt the main shell to look closer to the web app layout:
      top app bar, left library panel, central canvas, right inspector panel.
  - Added Library and Inspector hide/show controls in the top bar.
  - Kept the Tools panel collapsible and default-collapsed.
  - Moved the favourite pen bar to a floating side rail similar to the web app.
  - Kept zoom/fit/lock in the top bar and added a canvas-side zoom rail.


Additional v0.5 UI correction:
  - Library and Inspector no longer permanently consume left/right screen space.
  - They open as overlay side panels from the top bar and stay hidden by default.
  - The centre writing canvas now uses the full screen area when panels are closed.
  - Buttons and floating rails have been restyled to match the web app colours more closely.
  - The page fit calculation now runs against the real canvas width instead of the squeezed three-column layout.

First launch:
  1. Tap Choose / reconnect storage folder in the Inspector, or use the first-run prompt.
  2. Choose or create a user-owned folder such as Documents/InkForge.
  3. InkForge creates manifest.json, workspaces/default, pages, notebooks, exports, snapshots, trash, audio, and logs.

Important:
  - v0.5 is a UI-parity recovery build after tablet feedback showing the native UI was still too far from the web app.
  - Test with non-critical notes first before relying on it for important work.
  - OCR uses Google ML Kit and Android Studio will download the dependency during Gradle sync.
  - PDF import renders PDF pages into locked PDF background layers, with annotation layers above.

Main included features:
  - Native pressure-aware writing canvas
  - Web-style top app bar
  - Collapsible Tools panel
  - Collapsible Library and Inspector side panels
  - Stylus-first drawing
  - Finger pan and two-finger pinch zoom
  - Hex ink and fill color fields
  - Pen size and opacity
  - Favourite pen presets
  - Multiple pen types
  - Eraser
  - Select/move objects
  - Lasso multi-object selection
  - Group and ungroup selected objects
  - Align and distribute selected objects
  - Text and sticky notes
  - Image import using Android document picker
  - PDF import as annotatable notebook pages
  - OCR on the current rendered page
  - Audio recording saved to the selected InkForge folder
  - Strokes made during recording are linked to the active audio clip timeline
  - Shape tools: line, arrow, rectangle, ellipse, circle, compass circle, triangle, diamond, flowchart, connector
  - Page templates: ruled, plain, grid, dotted, three-line, Cornell, planner, music
  - Notebooks and pages
  - Library dialog
  - Trash current page and restore latest trashed page
  - Layers with show/hide and lock
  - PNG/PDF export to the exports folder
  - Current-page and all-pages PDF export
  - Local snapshots
  - App icon based on the supplied pen icon with white background

Known native-alpha limitations:
  - The side panels now behave as overlays and are hidden by default so the writing page is the main focus, closer to the web app workflow. It is still a native reconstruction rather than pixel-perfect React UI.
  - OCR accuracy depends on handwriting/image quality and ML Kit language support.
  - PDF import currently renders pages as locked image backgrounds for annotation; it does not preserve original PDF vector/text objects.
  - Audio playback currently plays the latest page clip; a detailed timeline UI can be refined after tablet testing.
  - Lasso/geometry operations cover selection, grouping, alignment, distribution, and compass circles; advanced boolean shape operations can be added later if needed.
