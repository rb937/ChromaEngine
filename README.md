#  ChromaEngine
![Logo](media/Logo.svg)

A lightweight, non-destructive image editor and color-grading playground built from scratch in Java and JavaFX.

ChromaEngine bypasses high-level filtering libraries such as OpenCV and operates directly on Java-managed `int[]` ARGB buffers. The result is a compact processing core that is easy to understand, test, and extend for photo editing and 2D pixel-art workflows.

## Why I Built This

I originally developed ChromaEngine to solve a workflow bottleneck in my own 2D pixel art game development. Heavy, general-purpose software like Photoshop or GIMP felt too slow and bloated for repetitive tasks like recoloring character variants, stripping backgrounds, and adjusting the cinematic lighting of sprite sheets. 

I wanted a lightweight, custom-built tool that could mathematically process my game assets exactly how my game engine needed them, while simultaneously serving as a deep dive into Java memory management, bitwise operations, and linear algebra.

## Core Architecture & Features

* **Direct Pixel Buffers:** Extracts and mutates `int[]` ARGB data with O(n) color transforms.
* **Non-Destructive Preview:** Keeps imported, committed, and preview buffers separate so slider changes do not compound.
* **Edit History:** Maintains a bounded undo/redo history for committed edits.
* **Spatial Algorithms:** Utilizes Pythagorean distance-from-center calculations to dynamically generate cinematic Vignettes (both shadow and highlight borders).
* **Perceptual Luminance:** Implements industry-standard human-eye perception weights (`0.299 R + 0.587 G + 0.114 B`) for true Grayscale conversion and smart Vibrance/Saturation multipliers.
* **Responsive Preview Controls:** Processes previews on a single background worker, discards stale results and supports press-and-hold original comparison.
* **Session Convenience:** Remembers the last folder used for opening or exporting while the application remains open.
* **Image Transforms:** Undoable 90° rotation, horizontal/vertical flip, and nearest-neighbor resize.
* **Canvas:** Drop an image to fit it to the workspace. Drag or scroll to pan. Ctrl+wheel and pinch zoom around the pointer up to 16x. Smaller axes stay centered. Nearest-neighbor rendering keeps sprites sharp and the transparency checkerboard stays out of exports.

Choose **Transform > Resize image** to scale by ½×, 1×, 2×, 3×, 4× or 8×, or enter custom dimensions. The 16 to 512 px presets size the longest side. Clear **Keep aspect ratio** for square presets or independent dimensions. Resize uses the last applied image, so apply a filter first to keep it.

## Included Tools

* **Tone:** Contrast and brightness adjustments.
* **Time of Day:** Simulates cool night shadows and warm daylight, with an additional brightness control.
* **Color:** Saturation and smart vibrance controls.
* **Luminance:** Adjustable grayscale and color inversion.
* **Vignette:** Distance-based shadow or highlight borders.
* **Auto Outline** draws a 1 to 8 px border in transparent areas. It uses a darkened nearest sprite color by default. Select **Custom color** for a fixed color (initially black). Enable **Expand canvas** to add space on all sides, especially for sprites touching the image edges. Save as PNG to keep transparency.
* **Cleanup** replaces an isolated pixel when enough of its eight neighbors agree (five by default). Ties and pixels with a matching RGB neighbor stay unchanged. A transparent majority can clear a stray dot. **Protect highlights** keeps bright accents by default. Lower the threshold for edges or corners.
* **Edge Outlines:** Gaussian-smoothed Sobel detection with contour thinning, adjustable threshold, and a black-to-local-color control.

## Interface
![Interface Demo](media/Demo.gif)

Open or drop an image, then choose one of the nine filters in the strip below the canvas. Adjust the sliders and hold **Hold for original** to compare. **Apply** keeps the preview as an edit you can undo. **Cancel** returns to the last applied edit.

Use **Fit** to center the image, drag to pan, or zoom with the slider, buttons, Ctrl+wheel or pinch. The top toolbar includes transforms, history and PNG/JPEG export. Expand **Activity log** to review recent actions.

The [window icon](src/main/resources/com/chromaengine/image/icon.svg) uses solid SVG paths. JavaFX renders it at six sizes for the desktop. The [README logo](media/Logo.svg) includes the wordmark.

## Project Structure

```text
ChromaEngine/
├── src/main/
│   ├── java/com/chromaengine/
│   │   ├── ui/                      # JavaFX application, controller and filter registry
│   │   ├── core/                    # Image state, history and logging
│   │   └── filters/                 # Custom bitwise mathematical algorithms
│   │       ├── PixelFilter.java     # Base interface for the rendering pipeline
│   │       ├── BrightnessFilter.java
│   │       ├── AutoOutlineFilter.java
│   │       ├── OrphanPixelFilter.java
│   │       ├── EdgeOutlineFilter.java
│   │       ├── SaturationFilter.java
│   │       └── VignetteFilter.java
│   └── resources/com/chromaengine/
│       ├── classic.fxml              # Main editor layout
│       └── theme.css                # JavaFX theme
├── .gitignore                       # Target exclusions and IDE settings
├── pom.xml                          # Maven build configuration and dependencies
└── README.md                        # Project documentation
```
## Installation & Setup
### Prerequisites
* **Java Development Kit (JDK):** Java 21 or newer

* **Build Tool:** Apache Maven

#### Step 1: Clone the Repository
Open your terminal and pull the code to your local machine:

```Bash
git clone https://github.com/rb937/ChromaEngine
cd ChromaEngine
```
#### Step 2: Build the Engine
Use Maven to clean the directory, resolve any dependencies, and compile the custom filter classes

```Bash
mvn clean compile
```
The local JUnit suite is excluded from Git. A fresh clone has no tests. With local tests present, run

```Bash
mvn test
```
#### Step 3: Launch the Application
Once the Java classes are compiled, launch the JavaFX rendering UI
```Bash
mvn javafx:run
```

### Create a self-contained app

Use JavaFX's modular runtime-image packaging instead of a shaded/fat JAR:

```Bash
mvn clean javafx:jlink
```

On Windows, launch the result with `target\chromaengine-runtime\bin\chromaengine.bat`.
