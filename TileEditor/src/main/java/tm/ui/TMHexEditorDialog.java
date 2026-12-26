package tm.ui;

import tm.FileImage;
import tm.reversibleaction.ReversibleHexEditAction;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.nio.charset.StandardCharsets;

public class TMHexEditorDialog extends JDialog {

    private final TMUI ui;
    private TMView view;
    private FileImage fileImage;
    private byte[] data;

    private final HexTablePanel hexPanel;
    private final JScrollPane scrollPane;
    private final JLabel statusLabel = new JLabel("Offset: 00000000 | Byte: 00 (0) | UInt16 LE: 0000 (0)");
    private final JTextField gotoField = new JTextField(10);
    private final JTextField searchField = new JTextField(16);
    private final JComboBox<String> searchTypeBox = new JComboBox<>(new String[]{"Hex", "Texto"});

    public TMHexEditorDialog(TMUI ui, TMView view) {
        super(ui, "Hex Editor - " + view.getTitle(), false);
        this.ui = ui;
        this.view = view;
        this.fileImage = view.getFileImage();
        this.data = fileImage.getContents();

        setLayout(new BorderLayout(4, 4));
        setSize(960, 640);
        setLocationRelativeTo(ui);

        // Barra superior (Go To / Search / Undo / Redo / Copy / Paste)
        JToolBar topBar = new JToolBar();
        topBar.setFloatable(false);

        topBar.add(new JLabel(" Ir para (Hex): "));
        topBar.add(gotoField);
        JButton gotoBtn = new JButton("Ir");
        gotoBtn.addActionListener(e -> performGoTo());
        gotoField.addActionListener(e -> performGoTo());
        topBar.add(gotoBtn);

        topBar.addSeparator(new Dimension(12, 0));

        topBar.add(new JLabel(" Buscar: "));
        topBar.add(searchTypeBox);
        topBar.add(searchField);
        JButton searchBtn = new JButton("Próximo");
        searchBtn.addActionListener(e -> performSearch());
        searchField.addActionListener(e -> performSearch());
        topBar.add(searchBtn);

        topBar.addSeparator(new Dimension(12, 0));

        JButton undoBtn = new JButton("Desfazer");
        undoBtn.addActionListener(e -> performUndo());
        topBar.add(undoBtn);

        JButton redoBtn = new JButton("Refazer");
        redoBtn.addActionListener(e -> performRedo());
        topBar.add(redoBtn);

        topBar.addSeparator(new Dimension(12, 0));

        JButton copyBtn = new JButton("Copiar");
        copyBtn.addActionListener(e -> copySelection());
        topBar.add(copyBtn);

        JButton pasteBtn = new JButton("Colar");
        pasteBtn.addActionListener(e -> pasteAtCursor());
        topBar.add(pasteBtn);

        topBar.addSeparator(new Dimension(12, 0));

        JButton syncBtn = new JButton("Ir p/ Offset do Tile");
        syncBtn.addActionListener(e -> goToOffset(this.view.getOffset()));
        topBar.add(syncBtn);

        add(topBar, BorderLayout.NORTH);

        // Área principal Hex + ASCII
        hexPanel = new HexTablePanel();
        scrollPane = new JScrollPane(hexPanel);
        scrollPane.getVerticalScrollBar().setUnitIncrement(hexPanel.rowHeight * 3);
        scrollPane.setColumnHeaderView(hexPanel.createHeaderPanel());
        add(scrollPane, BorderLayout.CENTER);

        // Barra de status / inspetor
        JPanel bottomBar = new JPanel(new BorderLayout());
        bottomBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        statusLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        bottomBar.add(statusLabel, BorderLayout.WEST);
        bottomBar.add(new JLabel("Shift+Setas/Arrastar seleciona | Ctrl+C/V | Ctrl+Z/Y | Ctrl+G | Ctrl+F | F3 | Tab Hex/ASCII"), BorderLayout.EAST);
        add(bottomBar, BorderLayout.SOUTH);

        // Atalhos globais na janela
        registerShortcut(KeyEvent.VK_G, InputEvent.CTRL_DOWN_MASK, () -> {
            gotoField.requestFocusInWindow();
            gotoField.selectAll();
        });
        registerShortcut(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK, () -> {
            searchField.requestFocusInWindow();
            searchField.selectAll();
        });
        registerShortcut(KeyEvent.VK_F3, 0, this::performSearch);
        registerShortcut(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK, this::performUndo);
        registerShortcut(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK, this::performRedo);

        updateStatus();
        goToOffset(view.getOffset());
    }

    private void registerShortcut(int keyCode, int modifiers, Runnable action) {
        KeyStroke ks = KeyStroke.getKeyStroke(keyCode, modifiers);
        getRootPane().registerKeyboardAction(e -> action.run(), ks, JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    public void attachView(TMView newView) {
        this.view = newView;
        this.fileImage = newView.getFileImage();
        this.data = fileImage.getContents();
        setTitle("Hex Editor - " + newView.getTitle());
        hexPanel.clearSelection();
        hexPanel.clampCursor();
        hexPanel.updatePreferredSize();
        hexPanel.repaint();
        updateStatus();
    }

    public void refreshFromModel() {
        SwingUtilities.invokeLater(() -> {
            hexPanel.clampCursor();
            hexPanel.repaint();
            updateStatus();
        });
    }

    private void performUndo() {
        if (view != null && view.canUndo()) {
            view.undo();
            ui.refreshUndoRedo();
            refreshFromModel();
        }
    }

    private void performRedo() {
        if (view != null && view.canRedo()) {
            view.redo();
            ui.refreshUndoRedo();
            refreshFromModel();
        }
    }

    private void applyByteChange(int offset, byte[] oldBytes, byte[] newBytes, String label) {
        if (offset < 0 || offset + newBytes.length > data.length) return;
        System.arraycopy(newBytes, 0, data, offset, newBytes.length);

        ReversibleHexEditAction action = new ReversibleHexEditAction(
                label, ui, fileImage, offset, oldBytes, newBytes, this::refreshFromModel
        );
        view.addReversibleAction(action);

        onDataModified();
    }

    private void copySelection() {
        if (data == null || data.length == 0) return;
        int start = hexPanel.getSelectionStart();
        int end = hexPanel.getSelectionEnd();
        StringBuilder sb = new StringBuilder();
        for (int i = start; i <= end; i++) {
            if (i > start) sb.append(' ');
            sb.append(String.format("%02X", data[i] & 0xFF));
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
        updateStatus();
    }

    private void pasteAtCursor() {
        if (data == null || data.length == 0) return;
        try {
            Object raw = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (!(raw instanceof String)) return;
            String cleaned = ((String) raw).replaceAll("\\s+", "").replace("0x", "").replace("0X", "");
            if (cleaned.isEmpty() || cleaned.length() % 2 != 0) {
                JOptionPane.showMessageDialog(this, "A área de transferência não contém uma sequência hex válida (nº par de dígitos).", "Hex Editor", JOptionPane.ERROR_MESSAGE);
                return;
            }
            byte[] newBytes = new byte[cleaned.length() / 2];
            for (int i = 0; i < newBytes.length; i++) {
                newBytes[i] = (byte) Integer.parseInt(cleaned.substring(i * 2, i * 2 + 2), 16);
            }

            int start = hexPanel.cursor;
            int len = Math.min(newBytes.length, data.length - start);
            if (len <= 0) return;

            byte[] slicedNew = new byte[len];
            byte[] oldBytes = new byte[len];
            System.arraycopy(newBytes, 0, slicedNew, 0, len);
            System.arraycopy(data, start, oldBytes, 0, len);

            applyByteChange(start, oldBytes, slicedNew, len == 1 ? "Hex Edit" : "Hex Paste (" + len + " bytes)");
            hexPanel.selAnchor = start;
            hexPanel.cursor = start + len - 1;
            hexPanel.highNibble = true;
            hexPanel.ensureCursorVisible();
            hexPanel.repaint();
            updateStatus();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao colar bytes hexadecimais.", "Hex Editor", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void performGoTo() {
        String txt = gotoField.getText().trim().replace("0x", "").replace("0X", "");
        if (txt.isEmpty()) return;
        try {
            int offset = Integer.parseInt(txt, 16);
            goToOffset(offset);
            hexPanel.requestFocusInWindow();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Offset hexadecimal inválido.", "Hex Editor", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void goToOffset(int offset) {
        if (data == null || data.length == 0) return;
        offset = Math.max(0, Math.min(offset, data.length - 1));
        hexPanel.cursor = offset;
        hexPanel.selAnchor = offset;
        hexPanel.highNibble = true;
        hexPanel.ensureCursorVisible();
        hexPanel.repaint();
        updateStatus();
    }

    private void performSearch() {
        String query = searchField.getText();
        if (query == null || query.isEmpty() || data.length == 0) return;

        byte[] needle;
        if ("Hex".equals(searchTypeBox.getSelectedItem())) {
            String cleaned = query.replaceAll("\\s+", "").replace("0x", "").replace("0X", "");
            if (cleaned.length() % 2 != 0) {
                JOptionPane.showMessageDialog(this, "Digite um número par de dígitos hex (ex: 1A 2B FF).", "Hex Editor", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                needle = new byte[cleaned.length() / 2];
                for (int i = 0; i < needle.length; i++) {
                    needle[i] = (byte) Integer.parseInt(cleaned.substring(i * 2, i * 2 + 2), 16);
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Sequência hexadecimal inválida.", "Hex Editor", JOptionPane.ERROR_MESSAGE);
                return;
            }
        } else {
            needle = query.getBytes(StandardCharsets.ISO_8859_1);
        }

        if (needle.length == 0) return;

        int start = hexPanel.cursor + 1;
        int found = indexOf(data, needle, start);
        if (found == -1 && start > 0) {
            found = indexOf(data, needle, 0);
        }

        if (found >= 0) {
            hexPanel.selAnchor = found;
            hexPanel.cursor = found + needle.length - 1;
            hexPanel.highNibble = true;
            hexPanel.ensureCursorVisible();
            hexPanel.repaint();
            updateStatus();
            hexPanel.requestFocusInWindow();
        } else {
            JOptionPane.showMessageDialog(this, "Sequência não encontrada.", "Hex Editor", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private int indexOf(byte[] haystack, byte[] needle, int from) {
        int max = haystack.length - needle.length;
        for (int i = Math.max(0, from); i <= max; i++) {
            boolean match = true;
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    match = false;
                    break;
                }
            }
            if (match) return i;
        }
        return -1;
    }

    private void onDataModified() {
        ui.fileImageModified(fileImage);
        for (TMView v : fileImage.getViews()) {
            v.getEditorCanvas().unpackPixels();
            v.getEditorCanvas().redraw();
            v.repaint();
        }
        updateStatus();
    }

    private void updateStatus() {
        if (data == null || data.length == 0) {
            statusLabel.setText("Arquivo vazio");
            return;
        }
        int c = hexPanel.cursor;
        int b = data[c] & 0xFF;
        String u16Text = "-";
        if (c + 1 < data.length) {
            int u16 = ((data[c] & 0xFF) | ((data[c + 1] & 0xFF) << 8));
            u16Text = String.format("%04X (%d)", u16, u16);
        }
        int selCount = hexPanel.getSelectionEnd() - hexPanel.getSelectionStart() + 1;
        String selText = selCount > 1 ? String.format(" | Sel: %d bytes", selCount) : "";
        statusLabel.setText(String.format(
                "Offset: %08X | Byte: %02X (%d) | UInt16 LE: %s | Tam: %d bytes | Foco: %s%s",
                c, b, b, u16Text, data.length, hexPanel.editAscii ? "ASCII" : "HEX", selText
        ));
    }

    private class HexTablePanel extends JPanel {
        static final int BYTES_PER_ROW = 16;
        final Font font = new Font(Font.MONOSPACED, Font.PLAIN, 14);
        final int charWidth;
        final int rowHeight;
        final int offsetX = 8;
        final int hexStartX;
        final int asciiStartX;

        int cursor = 0;
        int selAnchor = 0;
        boolean highNibble = true;
        boolean editAscii = false;

        HexTablePanel() {
            setFocusable(true);
            setFont(font);
            FontMetrics fm = getFontMetrics(font);
            charWidth = fm.charWidth('0');
            rowHeight = fm.getHeight() + 4;
            hexStartX = offsetX + charWidth * 10;
            asciiStartX = hexStartX + charWidth * (BYTES_PER_ROW * 3 + 2);

            updatePreferredSize();

            MouseAdapter mouseHandler = new MouseAdapter() {
                private int posFromEvent(MouseEvent e) {
                    int row = e.getY() / rowHeight;
                    if (row < 0) return -1;
                    int x = e.getX();
                    int col = -1;
                    if (x >= hexStartX && x < asciiStartX - charWidth) {
                        col = (x - hexStartX) / (charWidth * 3);
                        editAscii = false;
                    } else if (x >= asciiStartX) {
                        col = (x - asciiStartX) / charWidth;
                        editAscii = true;
                    }
                    if (col >= 0 && col < BYTES_PER_ROW) {
                        int newPos = row * BYTES_PER_ROW + col;
                        if (newPos >= 0 && newPos < data.length) {
                            return newPos;
                        }
                    }
                    return -1;
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    int newPos = posFromEvent(e);
                    if (newPos >= 0) {
                        cursor = newPos;
                        if (!e.isShiftDown()) {
                            selAnchor = newPos;
                        }
                        highNibble = true;
                        repaint();
                        updateStatus();
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    int newPos = posFromEvent(e);
                    if (newPos >= 0) {
                        cursor = newPos;
                        highNibble = true;
                        ensureCursorVisible();
                        repaint();
                        updateStatus();
                    }
                }
            };
            addMouseListener(mouseHandler);
            addMouseMotionListener(mouseHandler);

            addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (data.length == 0) return;
                    if (e.isControlDown()) {
                        if (e.getKeyCode() == KeyEvent.VK_C) {
                            copySelection();
                            e.consume();
                            return;
                        }
                        if (e.getKeyCode() == KeyEvent.VK_V) {
                            pasteAtCursor();
                            e.consume();
                            return;
                        }
                    }
                    boolean extend = e.isShiftDown();
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_LEFT:
                            moveCursor(-1, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_RIGHT:
                            moveCursor(1, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_UP:
                            moveCursor(-BYTES_PER_ROW, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_DOWN:
                            moveCursor(BYTES_PER_ROW, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_PAGE_UP:
                            moveCursor(-BYTES_PER_ROW * 16, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_PAGE_DOWN:
                            moveCursor(BYTES_PER_ROW * 16, extend);
                            e.consume();
                            break;
                        case KeyEvent.VK_HOME:
                            cursor = (cursor / BYTES_PER_ROW) * BYTES_PER_ROW;
                            if (!extend) selAnchor = cursor;
                            highNibble = true;
                            ensureCursorVisible();
                            repaint();
                            updateStatus();
                            e.consume();
                            break;
                        case KeyEvent.VK_END:
                            cursor = Math.min(data.length - 1, ((cursor / BYTES_PER_ROW) + 1) * BYTES_PER_ROW - 1);
                            if (!extend) selAnchor = cursor;
                            highNibble = true;
                            ensureCursorVisible();
                            repaint();
                            updateStatus();
                            e.consume();
                            break;
                        case KeyEvent.VK_TAB:
                            editAscii = !editAscii;
                            highNibble = true;
                            repaint();
                            updateStatus();
                            e.consume();
                            break;
                    }
                }

                @Override
                public void keyTyped(KeyEvent e) {
                    if (data.length == 0 || e.isControlDown() || e.isAltDown() || e.isMetaDown()) return;
                    char ch = e.getKeyChar();
                    if (ch == KeyEvent.CHAR_UNDEFINED || ch == '\t' || ch == '\n' || ch == '\b') return;

                    if (editAscii) {
                        if (ch >= 32 && ch <= 255) {
                            byte oldB = data[cursor];
                            byte newB = (byte) ch;
                            applyByteChange(cursor, new byte[]{oldB}, new byte[]{newB}, "Hex Edit");
                            moveCursor(1, false);
                        }
                    } else {
                        int val = Character.digit(ch, 16);
                        if (val >= 0) {
                            byte oldB = data[cursor];
                            int cur = oldB & 0xFF;
                            if (highNibble) {
                                cur = (val << 4) | (cur & 0x0F);
                                applyByteChange(cursor, new byte[]{oldB}, new byte[]{(byte) cur}, "Hex Edit");
                                highNibble = false;
                            } else {
                                cur = (cur & 0xF0) | val;
                                applyByteChange(cursor, new byte[]{oldB}, new byte[]{(byte) cur}, "Hex Edit");
                                highNibble = true;
                                moveCursor(1, false);
                            }
                            repaint();
                        }
                    }
                }
            });
        }

        int getSelectionStart() {
            return Math.min(cursor, selAnchor);
        }

        int getSelectionEnd() {
            return Math.max(cursor, selAnchor);
        }

        void clearSelection() {
            selAnchor = cursor;
        }

        void moveCursor(int delta, boolean extend) {
            cursor = Math.max(0, Math.min(data.length - 1, cursor + delta));
            if (!extend) {
                selAnchor = cursor;
            }
            highNibble = true;
            ensureCursorVisible();
            repaint();
            updateStatus();
        }

        void clampCursor() {
            if (data.length == 0) {
                cursor = 0;
                selAnchor = 0;
            } else {
                cursor = Math.max(0, Math.min(cursor, data.length - 1));
                selAnchor = Math.max(0, Math.min(selAnchor, data.length - 1));
            }
        }

        void ensureCursorVisible() {
            int row = cursor / BYTES_PER_ROW;
            int y = row * rowHeight;
            scrollRectToVisible(new Rectangle(0, y, getWidth(), rowHeight * 2));
        }

        void updatePreferredSize() {
            int rows = Math.max(1, (data.length + BYTES_PER_ROW - 1) / BYTES_PER_ROW);
            int width = asciiStartX + charWidth * (BYTES_PER_ROW + 2);
            setPreferredSize(new Dimension(width, rows * rowHeight));
            revalidate();
        }

        JPanel createHeaderPanel() {
            JPanel header = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    g.setFont(font);
                    FontMetrics fm = g.getFontMetrics();
                    int baseY = fm.getAscent() + 2;
                    g.setColor(new Color(130, 170, 255));
                    g.drawString("Offset(h)", offsetX, baseY);
                    for (int col = 0; col < BYTES_PER_ROW; col++) {
                        g.drawString(String.format("%02X", col), hexStartX + col * charWidth * 3, baseY);
                    }
                    g.drawString("Texto ASCII", asciiStartX, baseY);
                }
            };
            header.setPreferredSize(new Dimension(getPreferredSize().width, rowHeight));
            return header;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (data == null || data.length == 0) return;

            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            Rectangle clip = g.getClipBounds();
            int firstRow = Math.max(0, clip.y / rowHeight);
            int lastRow = Math.min((data.length - 1) / BYTES_PER_ROW, (clip.y + clip.height) / rowHeight + 1);

            int selStart = getSelectionStart();
            int selEnd = getSelectionEnd();

            Color bg = getBackground();
            Color fg = getForeground();
            Color offsetColor = new Color(130, 170, 255);
            Color cursorBg = new Color(65, 115, 200);
            Color mirrorBg = new Color(75, 85, 105);
            Color selBg = new Color(50, 90, 150, 140);

            g.setColor(bg);
            g.fillRect(clip.x, clip.y, clip.width, clip.height);

            for (int row = firstRow; row <= lastRow; row++) {
                int y = row * rowHeight;
                int baseY = y + fm.getAscent() + 2;
                int rowOffset = row * BYTES_PER_ROW;

                g.setColor(offsetColor);
                g.drawString(String.format("%08X", rowOffset), offsetX, baseY);

                for (int col = 0; col < BYTES_PER_ROW; col++) {
                    int idx = rowOffset + col;
                    if (idx >= data.length) break;

                    int b = data[idx] & 0xFF;
                    int hx = hexStartX + col * charWidth * 3;
                    int ax = asciiStartX + col * charWidth;

                    boolean inSel = (idx >= selStart && idx <= selEnd);
                    if (idx == cursor) {
                        g.setColor(editAscii ? mirrorBg : cursorBg);
                        g.fillRect(hx - 1, y, charWidth * 2 + 2, rowHeight);

                        g.setColor(editAscii ? cursorBg : mirrorBg);
                        g.fillRect(ax, y, charWidth, rowHeight);
                    } else if (inSel) {
                        g.setColor(selBg);
                        g.fillRect(hx - 1, y, charWidth * 2 + 2, rowHeight);
                        g.fillRect(ax, y, charWidth, rowHeight);
                    }

                    g.setColor((idx == cursor || inSel) ? Color.WHITE : fg);
                    g.drawString(String.format("%02X", b), hx, baseY);

                    char ch = (b >= 32 && b <= 126) ? (char) b : '.';
                    g.drawString(String.valueOf(ch), ax, baseY);
                }
            }
        }
    }
}