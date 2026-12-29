# ChromaEngine
![Logo](media/Logo.svg)

A lightweight, non-destructive image editor and color-grading playground built from scratch in Java and JavaFX.

ChromaEngine bypasses high-level filtering libraries such as OpenCV and operates directly on Java-managed `int[]` ARGB buffers. The result is a compact processing core that is easy to understand, test, and extend for photo editing and 2D pixel-art workflows.

## Why I Built This

I originally developed ChromaEngine to solve a workflow bottleneck in my own 2D pixel art game development. Heavy, general-purpose software like Photoshop or GIMP felt too slow and bloated for repetitive tasks like recoloring character variants, stripping backgrounds, and adjusting the cinematic lighting of sprite sheets.

I wanted a lightweight, custom-built tool that could mathematically process my game assets exactly how my game engine needed them, while simultaneously serving as a deep dive into Java memory management, bitwise operations, and linear algebra.

## Core Architecture & Features

* **Direct Pixel Buffers:** Extracts and mutates `int[]` ARGB data with O(n) color transforms.
* **Non-Destructive Preview:** Keeps imported, committed, and preview buffers separate so slider changes do not compound.
* **Edit History:** Keeps up to 20 undo steps, including changes to image dimensions from resizing, rotating, expanding an outline, or converting an image to pixel art.
* **Spatial Algorithms:** Uses distance from the center for vignettes, Sobel gradients for edge detection, and distance from transparency to shade sprites.
* **Perceptual Luminance:** Implements industry-standard human-eye perception weights (`0.299 R + 0.587 G + 0.114 B`) for true Grayscale conversion and smart Vibrance/Saturation multipliers.
* **Responsive Preview Controls:** Processes previews on a single background worker and discards stale results when I switch tools or move a slider. The editor shows processing time and how many pixels changed.
* **Session Convenience:** Remembers the last folder used for opening or exporting while the application remains open.
* **Image Transforms:** Undoable 90° rotation, horizontal/vertical flip, and nearest-neighbor resize.
* **Canvas:** Drop an image to fit it to the workspace. Drag or scroll to pan. Ctrl+wheel and pinch zoom around the pointer up to 16x. Smaller axes stay centered. Nearest-neighbor rendering keeps sprites sharp and the transparency checkerboard stays out of exports.

Choose **Transform > Resize image** to scale by ½×, 1×, 2×, 3×, 4× or 8×, or enter custom dimensions. The 16 to 512 px presets size the longest side. Clear **Keep aspect ratio** for square presets or independent dimensions. Resize uses the last applied image, so apply a filter first to keep it.

## Included Tools

* **Tone:** Contrast and brightness adjustments.
* **Time of Day:** Simulates cool night shadows and warm daylight, with an additional brightness control.
* **Color:** Saturation and smart vibrance controls.
* **Grayscale** lets me blend the original colors with their weighted grayscale values.
* **Invert Colors** reverses the RGB channels while keeping the original opacity.
* **Vignette:** Distance-based shadow or highlight borders.
* **Auto Outline** draws a 1 to 8 px border in transparent areas. It uses a darkened nearest sprite color by default. Select **Custom color** for a fixed color (initially black). Enable **Expand canvas** to add space on all sides, especially for sprites touching the image edges. Save as PNG to keep transparency.
* **Pixel Art** reduces the image using 1 to 64 px blocks. Transparent samples are skipped. The median-cut palette has a selectable limit of 4 to 64 colors, with optional ordered dithering. Apply to keep the new dimensions, or Cancel to restore the previous size.
* **Lighting** shades a sprite using distance from transparency. Set the light angle (0° right, 90° up) and strength. Highlights shift toward yellow and shadows toward violet. Neutral grays and alpha stay unchanged.
* **Cleanup** replaces an isolated pixel when enough of its eight neighbors agree (five by default). Ties and pixels with a matching RGB neighbor stay unchanged. A transparent majority can clear a stray dot. **Protect highlights** keeps bright accents by default. Lower the threshold for edges or corners.
* **Edge Outline** uses Gaussian smoothing and Sobel detection to find contours inside an image. Adjust the detection threshold and blend the line color from black toward the local image color.
* **Replace Color** swaps a color across a single sprite or an entire sheet. I use it to create character variants without having to recolor every frame by hand.

### Recolor a sprite or sprite sheet

1. Open **Sprite Tools** (Alt+4). Click a visible pixel on the canvas or a palette swatch to set **From**. Press **Pick** to sample again. The eyedropper always reads the last applied image, even while previewing a change.
2. Set **To** with the color picker or right-click a swatch. The palette counts distinct visible RGB colors and shows the 256 most frequent ones, 14 at a time. Pixels with the same RGB value count together even when their opacity differs. Hover for hex values and pixel counts. Use the arrows to page through swatches.
3. Leave **Tolerance** at zero for an exact RGB match. Increase it to include nearby colors. **Keep shading** carries lighter and darker variations into the replacement. Clear it for a flat color. Each pixel keeps its original opacity, and fully transparent pixels are skipped.
4. Select **Show changes** to mark affected pixels in pink. The pink overlay stays out of the saved image. **Apply** keeps the replacement and **Cancel** brings back the previous colors.

## Interface
![Earlier ChromaEngine interface](media/Demo.gif)

*The demo shows an earlier build. The current editor groups the tools below the canvas.*

Open or drop a PNG, JPEG, BMP, or GIF onto the canvas. ChromaEngine reads the first frame of an animated GIF.

| Shortcut | Group | Tools |
| --- | --- | --- |
| Alt+1 | Adjust | Tone, Color, Grayscale, Invert Colors |
| Alt+2 | Effects | Time of Day, Vignette, Edge Outline, Auto Outline |
| Alt+3 | Pixel Art | Cleanup, Pixel Art, Lighting |
| Alt+4 | Sprite Tools | Replace Color, palette and eyedropper |
| Alt+5 | Transform | Rotate, flip and resize |

I can drag a slider, hold **B** or the **Hold for original** button to compare with the imported image, then choose **Apply** or **Cancel**. Apply a preview before switching tools to keep it. Transforms take effect immediately and support **Undo**.

**Show changes** highlights affected pixels in pink for same-size filters and Auto Outline. When Pixel Art changes the dimensions, the preview shows the new size instead of a pixel count. Expand **Activity log** to review applied edits and processing times.

Use **Fit** to center the image, drag to pan, or zoom with the slider, buttons, Ctrl+wheel or pinch. The top toolbar keeps Open, Save, Undo, Redo, Reset, and Close image within reach.

**Save** exports the current preview, even before I apply it. Choose PNG to keep transparency or JPEG to flatten it against black. The file type list includes 1×, 2×, 4×, and 8× exports. The size in the list shows the output dimensions. Scaling uses nearest-neighbor replication and leaves the document and undo history unchanged. Scaled exports are limited to 32,768 px per side and 100 megapixels.

Use Ctrl+O to open, Ctrl+S to save, Ctrl+Z to undo and Ctrl+Y or Ctrl+Shift+Z to redo. The editor asks before discarding unsaved changes when opening or dropping another image, resetting, closing the image, or quitting.

The [window icon](src/main/resources/com/chromaengine/image/icon.svg) uses solid SVG paths. JavaFX renders it at six sizes for the desktop. The [README logo](media/Logo.svg) includes the wordmark.

## Project Structure

```text
ChromaEngine/
├── media/                          # Logo and interface demo
├── src/main/
│   ├── java/
│   │   ├── module-info.java
│   │   └── com/chromaengine/
│   │       ├── core/               # ImageManager, history, export and logging
│   │       ├── filters/            # PixelFilter, handwritten filters and palette extraction
│   │       └── ui/                 # JavaFX canvas, tool groups, palette bar and dialogs
│   └── resources/com/chromaengine/
│       ├── classic.fxml            # Editor layout and grouped bottom controls
│       ├── theme.css               # JavaFX theme
│       └── image/                  # SVG and Windows icons
├── .gitignore
├── pom.xml                         # Maven build configuration and dependencies
└── README.md
```

## Installation & Setup

### Prerequisites

* JDK 21 or newer. Maven targets Java 21 even when I build with a newer JDK.
* Apache Maven. The project pulls in JavaFX 21.0.2 through Maven.

#### Step 1. Clone the Repository

```bash
git clone https://github.com/rb937/ChromaEngine
cd ChromaEngine
```

#### Step 2. Build the Engine

Use Maven to clean the build directory, resolve dependencies, and compile the application.

```bash
mvn clean compile
```

I keep the JUnit suite local, so a fresh clone won't include the tests. With the local suite present, run `mvn clean test`.

#### Step 3. Launch the Application

```bash
mvn javafx:run
```

### Create a self-contained app

The JavaFX Maven plugin can bundle ChromaEngine with its own Java runtime.

```bash
mvn clean compile javafx:jlink
```

On Windows, launch `target\chromaengine-runtime\bin\chromaengine.bat`. Keep the runtime directory together and copy it outside `target` if you want to keep it through the next `mvn clean`.
