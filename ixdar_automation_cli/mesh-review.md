# Reviewing a DSL mesh

Open a file-backed DSL in the mesh viewer and press Ctrl+P. The original capture appears below the source. Drag in the live view to orbit, Shift-drag to pan, or click a surface to target a note. A source line highlights its geometry on hover. Click it to frame the selection. Notes follow DSL order. Selecting geometry scrolls to the closest group and leaves every thread visible. Clear selection returns to general notes.

Click a face to select a contributing statement. The viewer prefers smaller affected regions and uses placement to break ties. Tab and Shift+Tab cycle through alternatives. The selection above the input is what a new note will reference. Hover a posted note’s name to highlight its region. Click the name or the eye beside Reply to center the geometry in the visible view and scroll to its statement. General notes have no linked geometry or eye button.

Drag the vertical divider to resize the sidebar. With the sidebar open, press Ctrl+Shift+P to capture just the visible scene left of the divider and above the toolbar. Ctrl+P and + Capture save the full scene. Under Screenshots, swipe horizontally, use the wheel or drag the horizontal scrollbar to browse older images.

Click Attach to add a screenshot to your draft. Use + beside a linked screenshot to reuse it. A new capture joins the draft when you have selected a statement, typed text, attached an image or started editing or replying. Click the x beside a draft thumbnail to detach it. Scroll over the draft thumbnails to reach more than five. Enter posts the note with its images. Reply adds images to the thread. Edit lets you remove them. Click a posted thumbnail to open the annotated original.

To change an existing note, click + Image on that note and choose a screenshot. Attach or Detach saves immediately. Linked (n) jumps to a thread that uses the screenshot. Click again to cycle through the others. The trash icon deletes an unattached screenshot immediately. New captures end in `.dslnotes.png`. Git ignores local reviews, locks and captures.

The caret shows where typing goes. Type a note and press Enter. Reply adds to its thread. Edit changes the note. Delete removes the thread. Only the reviewer can accept a pending change by clicking Needs review. Click Done to reopen it.

Use the wheel or drag the source scrollbar to a float_curve. Both axes start at 0–1 and expand to include values outside that range. Hover over a control point or drag it to see its coordinates in the source header. Drag beyond the border to extend an axis. The expanded range stays in place through previews, undo and redo until you close the review. Click the plot to insert a control point or Shift-click a control point to remove it. Release previews the graph. Ctrl+Z and Ctrl+Shift+Z travel through edits. Ctrl+S writes the edited source if the on-disk text still matches the original.

Click a thumbnail or + Capture to draw. Click or drag around the wheel to select a hue. Drag on the image to draw freehand. Ctrl+S saves the drawing. Escape or X saves and returns to orbit. Ctrl+Z undoes a stroke and Ctrl+Shift+Z redoes it. After closing the editor, these shortcuts still update the saved drawing until you edit a curve or switch to another drawing. Each image keeps its own history until you exit mesh review.

## Responding offline

Run these commands from the checkout with the same model and sidecar. Supply either the DSL or its .dslnotes path.

```sh
uv run ixdar-notes list model.dsl
uv run ixdar-notes reply model.dsl NOTE_ID "Moved the column"
uv run ixdar-notes mark-needs-review model.dsl NOTE_ID
```

The viewer and offline commands share a binary `.dslnotes` file. Keep the original PNGs beside the model. Writers lock the adjacent `.lock` file and publish by atomic replacement. A stale viewer refuses to overwrite another writer's changes.

The eight ASCII bytes `DSLNOTES` and a 32-bit version number (2) precede source snapshots, captures with camera poses and vector strokes, and note threads with geometry anchors. Each collection starts with a 32-bit count. Strings use a 32-bit byte length followed by UTF-8. Coordinates use 32-bit floats, flags use one byte, and numbers are big-endian. The reader rejects earlier text files and leaves them untouched.
