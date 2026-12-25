# 9:16 Vertical Studio

## Flutter

Open **Vertical** next to **Graphics**. On narrow screens, swipe the tab row to the left. The preview icon opens the 9:16 output full-screen. The **Streaming** button lets you configure the server, key, resolution, and bitrate without starting a stream.

1. In **Scenes**, choose **New Scene** to start from scratch or **Copy Program** to reuse the horizontal Program layers. **Edit Sources** opens the 720 × 1280 canvas. Add a source or use an existing one. Tap and drag a layer, or use two fingers to resize it. The scene's three-dot menu lets you duplicate, rename, reorder, or delete it. To edit an older scene that shares the horizontal canvas, duplicate it first.
2. **Enable** pins a layout. **Link to Program** assigns it to the current horizontal scene. To organize multiple scenes, open **Links** and choose a layout for each one. **Follow Program** shows a cropped version of Program. **Keep Previous** retains the last available vertical layout. In Studio Mode, a change takes effect when the scene reaches Program. Disabling links preserves the assignments.
3. In **Output**, choose a fixed layout, linked scenes, the Program crop, or an image/blur background. Adjust position, size, and global graphics; stream, record, or enable **Backtrack** to save clips from the previous 15 to 120 seconds.

Size, crop, position, visibility, lock state, and order belong to each layer. Properties and filters are shared for reused sources. **3D Perspective** creates a local group so the effect applies only to that layer.

## Qt

In Qt, open **Tools → Live Production → Vertical 9:16**. The panel opens to **Scenes and Sources**; the **Output** tab contains capture modes, configuration, streaming, recording, and Backtrack. Create an empty scene or copy the visible and hidden layers from horizontal Program. Each new scene is saved to the collection's 720 × 1280 canvas. Output supports 720 × 1280 and 1080 × 1920.

Select a scene and tap **Edit 9:16 Sources**. Drag the preview to move the selected layer, or drag a blue corner to resize it proportionally. **Size** shows the layer width as a percentage of the canvas. Use the slider or **−** and **+** buttons. **Center** preserves the size and crop. **Framing…** lets you adjust width and height independently, change rotation, or apply a preset. **More Actions** contains properties, global graphics, 3D perspective, and the option to remove the layer.

**Enable** changes the vertical output layout. The editor preserves the horizontal scene and layer order. Qt and Flutter share the canvas and links. Compose provides scene selection in **Vertical 9:16 Output** settings.

When reusing a camera or video source, each canvas stores its own position, crop, and visibility. The source and its capture settings are shared. Create a new source if you need separate settings. Global graphics retain their shared behavior.

For **Screen (Android)**, open its **Properties** and tap **Authorize Screen Capture**. Android displays its capture prompt. If the screen layer is shared and you are editing vertically, the same action is available under **More Actions**. You can request permission again there if you dismiss the prompt or the session ends.

Follow Program, links to horizontal scenes, Program cropping, backgrounds, perspective, streaming, recording, and Backtrack remain available. Existing vertical scenes are retained. **Duplicate** copies one to the new canvas while keeping the original.

## Verification

- On the Samsung SM-S931B, Program was copied from Qt with four layers. The scene was saved on the secondary 720 × 1280 canvas.
- The copy was tested by dragging and cropping a layer, changing its order, hiding it, and unlocking it. The scene list and horizontal-source data matched their pre-test state. Native isolation and serialization checks also passed.
- Qt size controls were checked using the quick-control buttons and corner dragging. Both methods preserved aspect ratio, crop, and horizontal data. The **Output** tab opened with all three modes and retained the selected mode.
- Qt opened the system prompt from **Screen (Android)** properties. After permission was granted, Android started capture and the source adjusted again to horizontal rotation. Flutter and Compose use the same native button in their property inspectors.
- An isolated native-integration test on the Samsung verified Program copying, independent crop and visibility, Program changes in Studio Mode, links, and data retention after reloading the collection.
- The test app edited a color layer in Flutter and opened the same collection in Qt. The Qt preview displayed the vertical framing and active link. No public stream was used.
