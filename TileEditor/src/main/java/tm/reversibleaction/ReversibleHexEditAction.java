package tm.reversibleaction;

import tm.FileImage;
import tm.ui.TMUI;
import tm.ui.TMView;

public class ReversibleHexEditAction extends ReversibleAction {

    private final TMUI ui;
    private final FileImage fileImage;
    private final int offset;
    private final byte[] oldBytes;
    private final byte[] newBytes;
    private final Runnable onAfterChange;

    public ReversibleHexEditAction(
            String presentationName,
            TMUI ui,
            FileImage fileImage,
            int offset,
            byte[] oldBytes,
            byte[] newBytes,
            Runnable onAfterChange
    ) {
        super(presentationName);
        this.ui = ui;
        this.fileImage = fileImage;
        this.offset = offset;
        this.oldBytes = oldBytes.clone();
        this.newBytes = newBytes.clone();
        this.onAfterChange = onAfterChange;
    }

    private void apply(byte[] bytes) {
        byte[] data = fileImage.getContents();
        if (offset < 0 || offset + bytes.length > data.length) return;
        System.arraycopy(bytes, 0, data, offset, bytes.length);
        ui.fileImageModified(fileImage);
        for (TMView v : fileImage.getViews()) {
            v.getEditorCanvas().unpackPixels();
            v.getEditorCanvas().redraw();
            v.repaint();
        }
        if (onAfterChange != null) {
            onAfterChange.run();
        }
    }

    @Override
    public void undo() {
        apply(oldBytes);
    }

    @Override
    public void redo() {
        apply(newBytes);
    }

    @Override
    public boolean canUndo() {
        return true;
    }

    @Override
    public boolean canRedo() {
        return true;
    }
}