/*
*
*    Copyright (C) 2003 Kent Hansen.
*
*    This file is part of Tile Molester.
*
*    Tile Molester is free software; you can redistribute it and/or modify
*    it under the terms of the GNU General Public License as published by
*    the Free Software Foundation; either version 2 of the License, or
*    (at your option) any later version.
*
*    Tile Molester is distributed in the hope that it will be useful,
*    but WITHOUT ANY WARRANTY; without even the implied warranty of
*    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
*    GNU General Public License for more details.
*
*/

package tm.canvases;

import tm.TMPalette;
import tm.ui.TMUI;
import tm.ui.TMView;
import tm.tilecodecs.TileCodec;
import tm.treenodes.*;
import tm.reversibleaction.*;
import tm.utils.TMTools;

import java.nio.IntBuffer;
import java.util.Vector;
import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;

/**
*
* Tile canvas where pixels can be edited.
*
**/

public class TMEditorCanvas extends TMTileCanvas implements MouseInputListener {

    // custom cursors
    private Cursor zoomCursor;
    private Cursor pickupCursor;
    private Cursor brushCursor;
    private Cursor fillCursor;

    private TMSelectionCanvas selectionCanvas;

    private boolean isSelecting=false;
    private boolean hasAreaSelection=false;
    private boolean isFloatingSelecting=false;
    private boolean isDraggingPromotedSelection=false;
    private int dragOffsetX=0, dragOffsetY=0;
    private int dragStartTileX=0, dragStartTileY=0;
    private boolean isDrawingLine=false;
    private int selX1, selY1, selX2, selY2;

    private int lineX1, lineY1, lineX2, lineY2;
    private int colorDraw;
    private int filledColor;
    private int currentCol=0, currentRow=0;

    private TMUI ui;
    private TMView view;

    private Point moveViewPoint;
    private Point moveMousePoint;

    private int[] tempPixels = new int[8*8];
    private Vector modifiedTiles = new Vector(); // tiles modified by operation
    private Vector modifiedPixels = new Vector();
    private Point[][] gridCoords;

    private int blockWidth=1;
    private int blockHeight=1;
    private boolean rowInterleaved=false;
    private boolean showBlockGrid=false;

    private JPopupMenu popupMenu;
    private JMenuItem cutPopupItem;
    private JMenuItem copyPopupItem;
    private JMenuItem pastePopupItem;
    private JMenuItem clearPopupItem;
    private JMenuItem selectAllPopupItem;
    private JMenuItem mirrorPopupItem;
    private JMenuItem flipPopupItem;
    private JMenuItem rotateRightPopupItem;
    private JMenuItem rotateLeftPopupItem;
    private JMenuItem shiftLeftPopupItem;
    private JMenuItem shiftRightPopupItem;
    private JMenuItem shiftUpPopupItem;
    private JMenuItem shiftDownPopupItem;
    private JMenuItem stretchPopupItem;
    private JMenuItem hexEditorPopupItem;
    private int popupTileOffset = 0;

/**
*
* Creates an editor canvas for the given TMUI instance.
*
**/

    public TMEditorCanvas(TMUI ui, TMView view) {
        super(view.getFileImage().getContents());
        this.ui = ui;
        this.view = view;
        selectionCanvas = null;
        addMouseListener(this);
        addMouseMotionListener(this);

        // create custom cursors
        ClassLoader cl = getClass().getClassLoader();
        zoomCursor = Toolkit.getDefaultToolkit().createCustomCursor(new ImageIcon(cl.getResource("icons/ZoomCursor24.gif")).getImage(), new Point(8,7), "Zoom");
        pickupCursor = Toolkit.getDefaultToolkit().createCustomCursor(new ImageIcon(cl.getResource("icons/DropperCursor24.gif")).getImage(), new Point(6,19), "Dropper");
        brushCursor = Toolkit.getDefaultToolkit().createCustomCursor(new ImageIcon(cl.getResource("icons/BrushCursor24.gif")).getImage(), new Point(5,19), "Brush");
        fillCursor = Toolkit.getDefaultToolkit().createCustomCursor(new ImageIcon(cl.getResource("icons/FillCursor24.gif")).getImage(), new Point(5,16), "Fill");
        initPopupMenu();
    }

/**
*
* Paints the editor canvas.
*
**/

    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        drawBlockGrid(g);
        drawIntermediateSelection(g);
    }

/**
*
* Draws the block grid.
*
**/

    private void drawBlockGrid(Graphics g) {
        if (isBlockGridVisible()) {
            g.setColor(Color.blue);    // gridline color
            int blockRows = rows / blockHeight;
            if ((rows % blockHeight) != 0) blockRows++;
            int blockCols = cols / blockWidth;
            if ((cols % blockWidth) != 0) blockCols++;
            // draw horizontal lines
            for (int i = 1; i < blockRows; i++) {
                g.fillRect(0, (int)(i * scale * blockHeight * tileHeight), getWidth(), 2);
            }
            // draw vertical lines
            for (int i = 1; i < blockCols; i++) {
                g.fillRect((int)(i * scale * blockWidth * tileWidth), 0, 2, getHeight());
            }
        }
    }

/**
*
* Draws a frame around the current selection, if there is one.
*
**/

    private void drawIntermediateSelection(Graphics g) {
        if (isSelecting || hasAreaSelection) {
            int x1 = Math.min(selX1, selX2);
            int x2 = Math.max(selX1, selX2);
            int y1 = Math.min(selY1, selY2);
            int y2 = Math.max(selY1, selY2);
            int dimW = getScaledTileWidth();
            int dimH = getScaledTileHeight();
            g.setColor(Color.white);
            g.drawRect(x1 * dimW, y1 * dimH, (x2 - x1 + 1) * dimW - 1, (y2 - y1 + 1) * dimH - 1);
        }
    }

    public void clearAreaSelection() {
        if (hasAreaSelection || isSelecting) {
            hasAreaSelection = false;
            isSelecting = false;
            repaint();
        }
    }

///////////////////////////////////////////////////////////////////////////////
// Drawing/tool-related

/**
*
* The mouse was clicked inside the canvas.
*
**/

    public void mouseClicked(MouseEvent e) {
        e.getClickCount();
    }

/**
*
* Mouse entered the editor canvas.
* Switch to the proper cursor according to the current tool.
*
**/

    public void mouseEntered(MouseEvent e) {
        setToolTipText("");
        TMTools.ToolType tool = ui.getToolType();

        // Limpa seleção de área se o usuário mudou para outra ferramenta que não usa seleção
        if (hasAreaSelection && !tool.equals(TMTools.ToolType.SELECT_TOOL) && !tool.equals(TMTools.ToolType.MOVE_TOOL)) {
            clearAreaSelection();
        }

        if (tool.equals(TMTools.ToolType.SELECT_TOOL)) {
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        }
        else if (tool.equals(TMTools.ToolType.ZOOM_TOOL)) {
            setCursor(zoomCursor);
        }
        else if (tool.equals(TMTools.ToolType.PICKUP_TOOL)) {
            setCursor(pickupCursor);
        }
        else if (tool.equals(TMTools.ToolType.BRUSH_TOOL)) {
            setCursor(brushCursor);
        }
        else if (tool.equals(TMTools.ToolType.LINE_TOOL)) {
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        }
        else if (tool.equals(TMTools.ToolType.FILL_TOOL)) {
            setCursor(fillCursor);
        }
        else if (tool.equals(TMTools.ToolType.REPLACE_TOOL)) {
            setCursor(brushCursor);
        }
        else if (tool.equals(TMTools.ToolType.MOVE_TOOL)) {
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
    }

/**
*
* The mouse exited the canvas.
*
**/

    public void mouseExited(MouseEvent e) {
        ui.hideStatusBarCoords();
    }

/**
*
* Initiates relevant tool action.
*
**/

    public void mousePressed(MouseEvent e) {
        TMTools.ToolType tool = ui.getToolType();

        // Na ferramenta de Zoom, botão direito diminui o zoom e NÃO abre menu de contexto
        if (tool == TMTools.ToolType.ZOOM_TOOL) {
            if (SwingUtilities.isLeftMouseButton(e)) {
                ui.doZoomInCommand();
            }
            else if (SwingUtilities.isRightMouseButton(e)) {
                ui.doZoomOutCommand();
            }
            return;
        }

        if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
            maybeShowCanvasPopup(e);
            return;
        }

        // disable the keyboard events while a mouse action is in progress
        view.setKeysEnabled(false);

        boolean hadFloatingSelection = hasSelection();
        maybeApplySelection();

        // get pixel coordinate
        int x = (int)(e.getX() / scale);
        int y = (int)(e.getY() / scale);
        if (x < 0) x = 0;
        else if (x >= canvasWidth) x = canvasWidth - 1;
        if (y < 0) y = 0;
        else if (y >= canvasHeight) y = canvasHeight - 1;
        int tileX = x / 8;
        int tileY = y / 8;

        // Se clicar fora da área selecionada (ou com outra ferramenta), limpa a seleção de área
        if (hasAreaSelection) {
            if (tool != TMTools.ToolType.MOVE_TOOL || !isTileInsideAreaSelection(tileX, tileY)) {
                hasAreaSelection = false;
                repaint();
            }
        }

        switch (tool) {
            case SELECT_TOOL:
                selX1 = tileX;
                selY1 = tileY;
                selX2 = selX1;
                selY2 = selY1;
                isSelecting = true;
                hasAreaSelection = false;
                repaint();
                break;
            case PICKUP_TOOL:
                // get pixel under cursor
                int colorPickup = getPixel(x, y);
                if (e.getButton() == MouseEvent.BUTTON1) {
                    // set as foreground color
                    ui.setFGColor(colorPickup);
                }
                else {
                    // set as background color
                    ui.setBGColor(colorPickup);
                }
                break;
            case BRUSH_TOOL:
                colorDraw = getDrawColor(e.getButton());
                drawLine(x, y, x, y, true);
                redraw();
                if (ui.isHexEditorOpenFor(view.getFileImage())) {
                    packModifiedTiles();
                    ui.refreshHexEditor(view.getFileImage());
                }
                lineX1 = x;
                lineY1 = y;
                break;
            case LINE_TOOL:
                colorDraw = getDrawColor(e.getButton());
                drawLine(x, y, x, y, false);
                redraw();
                lineX1 = x;
                lineY1 = y;
                lineX2 = x;
                lineY2 = y;
                isDrawingLine = true;
                break;
            case FILL_TOOL:
                // get pixel under cursor
                int colorFill = getPixel(x, y);
                // get draw color
                colorDraw = getDrawColor(e.getButton());
                if (colorDraw != colorFill) {
                    // fill!
                    filledColor = colorFill;
                    floodFill(x, y);
                    commitDrawingOperation("Flood Fill");   // i18n
                }
                break;
            case REPLACE_TOOL:
                // get pixel under cursor
                int colorRplace = getPixel(x, y);
                colorDraw = getDrawColor(e.getButton());
                if (colorDraw != colorRplace) {
                    // replace all occurences of color
                    for (int i=0; i<canvasHeight; i++) {
                        for (int j=0; j<canvasWidth; j++) {
                            if (getPixel(j, i) == colorRplace) {
                                setPixelTraceable(j, i, colorDraw);
                            }
                        }
                    }
                    commitDrawingOperation("Color Replace");    // i18n
                }
                break;
            case MOVE_TOOL:
                if (hasAreaSelection && isTileInsideAreaSelection(tileX, tileY)) {
                    promoteAreaSelectionToFloating();
                    isSelecting = false;
                    isFloatingSelecting = false;
                    isDraggingPromotedSelection = true;
                    dragOffsetX = e.getX() - selectionCanvas.getX();
                    dragOffsetY = e.getY() - selectionCanvas.getY();
                    int dim = getScaledTileDim();
                    dragStartTileX = selectionCanvas.getX() / dim;
                    dragStartTileY = selectionCanvas.getY() / dim;
                } else if (!hadFloatingSelection && !hasSelection()) {
                    selX1 = tileX;
                    selY1 = tileY;
                    isSelecting = false;
                    isFloatingSelecting = false;
                    isDraggingPromotedSelection = false;
                    hasAreaSelection = false;
                    repaint();
                }
                break;
        }
    }

/**
*
* Called when user has pressed mouse button and is moving mouse.
*
**/

    public void mouseDragged(MouseEvent e) {
        // Ignora arrasto com botão direito para não redimensionar seleção ao abrir o menu
        if (!SwingUtilities.isLeftMouseButton(e)) {
            return;
        }

        // get the current tool
        TMTools.ToolType tool = ui.getToolType();
        if (tool == TMTools.ToolType.ZOOM_TOOL) {
            return;
        }

        // get pixel coordinate
        int x = (int)(e.getX() / scale);
        int y = (int)(e.getY() / scale);
        // bounds check
        if (x < 0) {
            x = 0;
        }
        else if (x >= canvasWidth) {
            x = canvasWidth - 1;
        }
        if (y < 0) {
            y = 0;
        }
        else if (y >= canvasHeight) {
            y = canvasHeight - 1;
        }

        switch (tool) {
            case SELECT_TOOL:
                isSelecting = true;
                // update selection
                selX2 = x / 8;
                selY2 = y / 8;
                repaint();
                break;
            case BRUSH_TOOL:
                drawLine(lineX1, lineY1, x, y, true);
                redraw();
                if (ui.isHexEditorOpenFor(view.getFileImage())) {
                    packModifiedTiles();
                    ui.refreshHexEditor(view.getFileImage());
                }
                lineX1 = x;
                lineY1 = y;
                break;
            case LINE_TOOL:
                if (isDrawingLine) {
                    if ((x != lineX2) || (y != lineY2)) {   // only if coordinates changed...
                        // "erase" old line
                        drawLine(lineX1, lineY1, lineX2, lineY2, false);
                        // draw new line
                        drawLine(lineX1, lineY1, x, y, false);
                        lineX2 = x;
                        lineY2 = y;
                        redraw();
                    }
                }
                break;
            case MOVE_TOOL:
                if (isDraggingPromotedSelection && hasSelection()) {
                    selectionCanvas.setLocation(e.getX() - dragOffsetX, e.getY() - dragOffsetY);
                    selectionCanvas.snapToGrid();
                    repaint();
                } else if (!hasSelection()) {
                    isSelecting = true;
                    isFloatingSelecting = true;
                    selX2 = x / 8;
                    selY2 = y / 8;
                    repaint();
                }
                break;
        }

        // update status bar coords
        currentCol = e.getX() / getScaledTileDim();
        currentRow = e.getY() / getScaledTileDim();
        ui.refreshStatusBar();
    }

/**
*
* Terminates relevant tool action.
*
**/

    public void mouseReleased(MouseEvent e) {
        // get the current tool
        TMTools.ToolType tool = ui.getToolType();

        if (tool == TMTools.ToolType.ZOOM_TOOL) {
            view.setKeysEnabled(true);
            return;
        }

        if (SwingUtilities.isLeftMouseButton(e)) {
            switch (tool) {
                case SELECT_TOOL:
                    if (isSelecting) {
                        isSelecting = false;
                        if (selX1 > selX2) {
                            int temp = selX1;
                            selX1 = selX2;
                            selX2 = temp;
                        }
                        if (selY1 > selY2) {
                            int temp = selY1;
                            selY1 = selY2;
                            selY2 = temp;
                        }
                        hasAreaSelection = true;
                        repaint();
                    }
                    break;
                case MOVE_TOOL:
                    if (isDraggingPromotedSelection) {
                        isDraggingPromotedSelection = false;
                        if (hasSelection()) {
                            selectionCanvas.snapToGrid();
                            int dim = getScaledTileDim();
                            int newTileX = selectionCanvas.getX() / dim;
                            int newTileY = selectionCanvas.getY() / dim;
                            if (newTileX != dragStartTileX || newTileY != dragStartTileY) {
                                view.addReversibleAction(
                                    new ReversibleMoveSelectionAction(
                                        selectionCanvas,
                                        dragStartTileX,
                                        dragStartTileY,
                                        newTileX,
                                        newTileY
                                    )
                                );
                            }
                        }
                    } else if (isFloatingSelecting) {
                        isSelecting = false;
                        isFloatingSelecting = false;
                        if (selX1 > selX2) {
                            int temp = selX1;
                            selX1 = selX2;
                            selX2 = temp;
                        }
                        if (selY1 > selY2) {
                            int temp = selY1;
                            selY1 = selY2;
                            selY2 = temp;
                        }

                        makeSelection(selX1, selY1, selX2 - selX1 + 1, selY2 - selY1 + 1);

                        view.addReversibleAction(
                            new ReversibleNewSelectionAction(selectionCanvas, this)
                        );
                    }
                    break;
                case BRUSH_TOOL:
                    if (!modifiedTiles.isEmpty()) {
                        commitDrawingOperation("Brush");    // i18n
                    }
                    break;
                case LINE_TOOL:
                    if (isDrawingLine) {
                        drawLine(lineX1, lineY1, lineX2, lineY2, false);
                        // draw the final line
                        isDrawingLine = false;
                        drawLine(lineX1, lineY1, lineX2, lineY2, true);
                        commitDrawingOperation("Line"); // i18n
                    }
                    break;
                default:
                    break;
            }
        }

        if (hasSelection() && e.isPopupTrigger()) {
            selectionCanvas.maybeShowPopup(e);
        } else {
            maybeShowCanvasPopup(e);
        }

        // enabled keyboard events again
        view.setKeysEnabled(true);
    }

/**
*
* The mouse was moved within the canvas.
*
**/

    public void mouseMoved(MouseEvent e) {
        // get pixel coordinate
        int x = (int)(e.getX() / scale);
        int y = (int)(e.getY() / scale);

        if (ui.getToolType().equals(TMTools.ToolType.PICKUP_TOOL)) {
            // get pixel under cursor
            int color = getPixel(x, y);
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            setToolTipText("R:"+r+" G:"+g+" B:"+b);
        }

        // update status bar coords
        currentCol = e.getX() / getScaledTileDim();
        currentRow = e.getY() / getScaledTileDim();
        ui.refreshStatusBar();
    }

    private void initPopupMenu() {
        popupMenu = new JPopupMenu();

        cutPopupItem = new JMenuItem(ui.xlate("Cut"));
        cutPopupItem.addActionListener(e -> ui.doCutCommand());
        popupMenu.add(cutPopupItem);

        copyPopupItem = new JMenuItem(ui.xlate("Copy"));
        copyPopupItem.addActionListener(e -> ui.doCopyCommand());
        popupMenu.add(copyPopupItem);

        pastePopupItem = new JMenuItem(ui.xlate("Paste"));
        pastePopupItem.addActionListener(e -> ui.doPasteCommand());
        popupMenu.add(pastePopupItem);

        clearPopupItem = new JMenuItem(ui.xlate("Clear"));
        clearPopupItem.addActionListener(e -> ui.doClearCommand());
        popupMenu.add(clearPopupItem);

        selectAllPopupItem = new JMenuItem(ui.xlate("Select_All"));
        selectAllPopupItem.addActionListener(e -> ui.doSelectAllCommand());
        popupMenu.add(selectAllPopupItem);

        popupMenu.addSeparator();

        mirrorPopupItem = new JMenuItem(ui.xlate("Mirror"));
        mirrorPopupItem.addActionListener(e -> ui.doMirrorCommand());
        popupMenu.add(mirrorPopupItem);

        flipPopupItem = new JMenuItem(ui.xlate("Flip"));
        flipPopupItem.addActionListener(e -> ui.doFlipCommand());
        popupMenu.add(flipPopupItem);

        popupMenu.addSeparator();

        rotateRightPopupItem = new JMenuItem(ui.xlate("Rotate_Right"));
        rotateRightPopupItem.addActionListener(e -> ui.doRotateRightCommand());
        popupMenu.add(rotateRightPopupItem);

        rotateLeftPopupItem = new JMenuItem(ui.xlate("Rotate_Left"));
        rotateLeftPopupItem.addActionListener(e -> ui.doRotateLeftCommand());
        popupMenu.add(rotateLeftPopupItem);

        popupMenu.addSeparator();

        shiftLeftPopupItem = new JMenuItem(ui.xlate("Shift_Left"));
        shiftLeftPopupItem.addActionListener(e -> ui.doShiftLeftCommand());
        popupMenu.add(shiftLeftPopupItem);

        shiftRightPopupItem = new JMenuItem(ui.xlate("Shift_Right"));
        shiftRightPopupItem.addActionListener(e -> ui.doShiftRightCommand());
        popupMenu.add(shiftRightPopupItem);

        shiftUpPopupItem = new JMenuItem(ui.xlate("Shift_Up"));
        shiftUpPopupItem.addActionListener(e -> ui.doShiftUpCommand());
        popupMenu.add(shiftUpPopupItem);

        shiftDownPopupItem = new JMenuItem(ui.xlate("Shift_Down"));
        shiftDownPopupItem.addActionListener(e -> ui.doShiftDownCommand());
        popupMenu.add(shiftDownPopupItem);

        popupMenu.addSeparator();

        stretchPopupItem = new JMenuItem(ui.xlate("Stretch"));
        stretchPopupItem.addActionListener(e -> ui.doStretchCommand());
        popupMenu.add(stretchPopupItem);

        popupMenu.addSeparator();
        hexEditorPopupItem = new JMenuItem("Hex Editor");
        hexEditorPopupItem.addActionListener(e -> {
            ui.doHexEditorCommand(popupTileOffset);
        });
        popupMenu.add(hexEditorPopupItem);
    }

    private boolean isTileInsideAreaSelection(int tileX, int tileY) {
        if (!hasAreaSelection) return false;
        int x1 = Math.min(selX1, selX2);
        int x2 = Math.max(selX1, selX2);
        int y1 = Math.min(selY1, selY2);
        int y2 = Math.max(selY1, selY2);
        return (tileX >= x1 && tileX <= x2 && tileY >= y1 && tileY <= y2);
    }

    private void maybeShowCanvasPopup(MouseEvent e) {
        if (!e.isPopupTrigger()) return;
        if (ui.getToolType() == TMTools.ToolType.ZOOM_TOOL) return;

        int tileX = (int)(e.getX() / scale) / 8;
        int tileY = (int)(e.getY() / scale) / 8;

        // Só abre dentro da seleção quando houver uma área marcada (ou em qualquer lugar se não houver seleção)
        if (hasAreaSelection && !isTileInsideAreaSelection(tileX, tileY)) {
            return;
        }

        boolean hasSel = hasAreaSelection || hasSelection();
        cutPopupItem.setEnabled(hasSel);
        copyPopupItem.setEnabled(hasSel);
        clearPopupItem.setEnabled(hasSel);
        pastePopupItem.setEnabled(ui.hasCopiedSelection());
        stretchPopupItem.setEnabled(hasSel);

        popupTileOffset = getOffsetAtPoint(e.getX(), e.getY());
        popupMenu.show(e.getComponent(), e.getX(), e.getY());
    }

/**
*
* Non-recursive algorithm that performs flood fill, starting at location (x,y).
*
**/

    public void floodFill(int x, int y) {
        Vector seeds = new Vector();
        seeds.add(new Point(x, y));
        while (!seeds.isEmpty()) {
            Point p = (Point)seeds.remove(0);
            x = p.x;
            y = p.y;
            if (getPixel(x, y) == colorDraw) continue;
            setPixelTraceable(x, y, colorDraw);

            // find left side, filling along the way
            int left = x-1;
            while ((left >= 0) && (getPixel(left, y) == filledColor)) {
                setPixelTraceable(left--, y, colorDraw);
            }
            left++;

            // find right side, filling along the way
            int right = x+1;
            while ((right < canvasWidth) && (getPixel(right, y) == filledColor)) {
                setPixelTraceable(right++, y, colorDraw);
            }
            right--;

            // check row above
            y--;
            if (y >= 0) {
                for (int i=left; i<=right; i++) {
                    if (getPixel(i, y) == filledColor) {
                        seeds.add(new Point(i, y));
                    }
                }
            }

            // check row below
            y += 2;
            if (y < canvasHeight) {
                for (int i=left; i<=right; i++) {
                    if (getPixel(i, y) == filledColor) {
                        seeds.add(new Point(i, y));
                    }
                }
            }
        }
    }

/**
*
* Replaces color with drawing color.
* This isn't used anymore because it's recursive at the pixel granularity,
* which caused stack overflows when filling moderately large areas.
* See the above method for a non-recursive implementation.
*
**/

    private void fillRecursive(int x, int y) {
        // bounds check
        if ((x < 0) || (y < 0) || (x >= canvasWidth) || (y >= canvasHeight)) return;

        // color check
        if (getPixel(x, y) != filledColor) return;

        // replace color
        setPixelTraceable(x, y, colorDraw);

        // call recursively
        fillRecursive(x+1, y);
        fillRecursive(x-1, y);
        fillRecursive(x, y+1);
        fillRecursive(x, y - 1);
    }

/**
*
* Draws a line from coordinates (x1,y1) to (x2,y2) in the pixel buffer,
* using the current draw color.
*
**/

    private void drawLine(int x1, int y1, int x2, int y2, boolean trace) {
        int dx = x2 - x1;
        int dy = y2 - y1;
        double delta;
        if (dx != 0) {
            delta = (double)dy / (double)dx;
        }
        else {
            delta = 100000.0; // infinity
        }
        if (delta > 1.0 || delta < -1.0) {
            delta = (double)dx / (double)dy;
            // step in y direction
            if (dy < 0) {
                double i = x2;
                for (int j=y2; j<=y1; j++) {
                    if (trace)
                        setPixelTraceable((int)i, j, colorDraw);
                    else
                        xorPixel((int)i, j);
                    i += delta;
                }
            }
            else {
                double i = x1;
                for (int j=y1; j<=y2; j++) {
                    if (trace)
                        setPixelTraceable((int)i, j, colorDraw);
                    else
                        xorPixel((int)i, j);
                    i += delta;
                }
            }
        }
        else {
            // step in x direction
            if (dx < 0) {
                double j = y2;
                for (int i=x2; i<=x1; i++) {
                    if (trace)
                        setPixelTraceable(i, (int)j, colorDraw);
                    else
                        xorPixel(i, (int)j);
                    j += delta;
                }
            }
            else {
                double j = y1;
                for (int i=x1; i<=x2; i++) {
                    if (trace)
                        setPixelTraceable(i, (int)j, colorDraw);
                    else
                        xorPixel(i, (int)j);
                    j += delta;
                }
            }
        }
    }

/**
*
* Sets the pixel at coordinate (x,y) in the canvas to the specified value,
* and signals that it has been modified.
*
**/

    protected void setPixelTraceable(int x, int y, int argb) {
        // mark the tile as modified
        tileModified(x/8, y/8);

        setPixel(x, y, argb);
    }

/**
*
* Marks the tile at location (col,row) in the grid as modified.
*
**/

    private void tileModified(int col, int row) {
        Point p = gridCoords[row][col];
        if (!modifiedTiles.contains(p)) {
            modifiedTiles.add(p);
            // save original pixels
            copyTilePixelsToBuffer(col, row, tempPixels, 0);
            IntBuffer ib = IntBuffer.allocate(8*8);
            ib.put(tempPixels);
            modifiedPixels.add(ib);
        }
    }

/**
*
* Copies the pixels for the tile at location (x,y) in the grid to the
* specified buffer, starting at the specified offset.
*
**/

    public void copyTilePixelsToBuffer(int x, int y, int[] buf, int ofs) {
        int pixOfs = (y * tileHeight * canvasWidth) + (x * tileWidth);
        for (int i = 0; i < tileHeight; i++) {
            for (int j = 0; j < tileWidth; j++) {
                buf[ofs++] = pixels[pixOfs++];
            }
            pixOfs += canvasWidth - tileWidth;
        }
    }

/**
*
* Copies the pixels in the buffer to the tile at location (x,y).
*
**/

    public void copyBufferToTilePixels(int x, int y, int[] buf, int ofs) {
        int pixOfs = (y * tileHeight * canvasWidth) + (x * tileWidth);
        for (int i = 0; i < tileHeight; i++) {
            for (int j = 0; j < tileWidth; j++) {
                pixels[pixOfs++] = buf[ofs++];
            }
            pixOfs += canvasWidth - tileWidth;
        }
    }

/**
*
* Commits a drawing operation: Encodes all the affected tiles,
* sets modified, eventually adds to Undo buffer, redraws tiles
*
**/

    private void packModifiedTiles() {
        for (int i = 0; i < modifiedTiles.size(); i++) {
            Point p = (Point) modifiedTiles.elementAt(i);
            packTile(p.x, p.y);
        }
    }

    private ReversibleTileModifyAction commitDrawingOperation(String name) {
        return commitDrawingOperation(name,true);
    }

    private ReversibleTileModifyAction commitDrawingOperation(String name, boolean undoable) {
        if (undoable && modifiedTiles.isEmpty()) {
            modifiedPixels.clear();
            return null;
        }
        // Undo-stuff
        BookmarkItemNode bookmark = view.createBookmark("");

        Point[] pts = new Point[modifiedTiles.size()];
        int[] oldPix = new int[pts.length * 8*8];
        int[] newPix = new int[pts.length * 8*8];

        for (int i=0; i<modifiedTiles.size(); i++) {
            Point p = (Point)modifiedTiles.elementAt(i);
            pts[i] = new Point(p);

            IntBuffer ib = (IntBuffer)modifiedPixels.elementAt(i);
            System.arraycopy(ib.array(), 0, oldPix, i * 8*8, 8*8);

            copyTilePixelsToBuffer(p.x, p.y, newPix, i * 8*8);

            packTile(p.x, p.y);
        }

            ReversibleTileModifyAction rtma = new ReversibleTileModifyAction(
                    name, this, bookmark, pts, oldPix, newPix
            );
        if (undoable) { //TODO: maybe will cause mem leak
            view.addReversibleAction(rtma);
        }

        redraw();

        modifiedTiles.clear();
        modifiedPixels.clear();
        return rtma; //Dirty fix; should return something simpler
    }

/**
*
* Gets the current tile column.
*
**/

    public int getCurrentCol() {
        return currentCol;
    }

/**
*
* Gets the current tile row.
*
**/

    public int getCurrentRow() {
        return currentRow;
    }

///////////////////////////////////////////////////////////////////////////////
// Selection-related

/**
*
* Copies the current selection to the specified canvas.
*
**/

    public TMSelectionCanvas copySelection() {
        if (hasAreaSelection) {
            int w = selX2 - selX1 + 1;
            int h = selY2 - selY1 + 1;
            return new TMSelectionCanvas(ui, this, selX1, selY1, w, h);
        }
        else if (!hasSelection()) {
            return new TMSelectionCanvas(ui, this, 0, 0, cols, rows);
        }
        else {
            return new TMSelectionCanvas(ui, selectionCanvas, 0, 0, selectionCanvas.getCols(), selectionCanvas.getRows());
        }
    }

    public TMSelectionCanvas cutSelection() {
        if (!hasAreaSelection && !hasSelection()) {
            selectAll();
        }

        if (hasAreaSelection) {
            int w = selX2 - selX1 + 1;
            int h = selY2 - selY1 + 1;
            TMSelectionCanvas copied = new TMSelectionCanvas(ui, this, selX1, selY1, w, h);

            for (int i = selY1; i <= selY2; i++) {
                for (int j = selX1; j <= selX2; j++) {
                    tileModified(j, i);
                }
            }
            setBlankPixels(ui.getBGColor(), selX1, selY1, selX2 + 1, selY2 + 1);
            commitDrawingOperation("Cut", true);
            repaint();
            return copied;
        }

        view.addReversibleAction(
            new ReversibleCutAction(
                selectionCanvas,
                this
            )
        );

        remove(selectionCanvas);
        repaint();
        return new TMSelectionCanvas(ui, selectionCanvas, 0, 0, selectionCanvas.getCols(), selectionCanvas.getRows());
    }

    public void clearSelection() {
        if (hasAreaSelection) {
            for (int i = selY1; i <= selY2; i++) {
                for (int j = selX1; j <= selX2; j++) {
                    tileModified(j, i);
                }
            }
            setBlankPixels(ui.getBGColor(), selX1, selY1, selX2 + 1, selY2 + 1);
            commitDrawingOperation("Clear", true);
            repaint();
            return;
        }

        if (hasSelection()) {
            view.addReversibleAction(
                new ReversibleClearAction(selectionCanvas, this)
            );
            remove(selectionCanvas);
            repaint();
        }
    }

    public void paste(TMSelectionCanvas canvas) {
        int destX = 0;
        int destY = 0;

        if (hasAreaSelection) {
            destX = Math.max(0, selX1);
            destY = Math.max(0, selY1);
        }
        else if (hasSelection()) {
            int dim = getScaledTileDim();
            destX = Math.max(0, selectionCanvas.getX() / dim);
            destY = Math.max(0, selectionCanvas.getY() / dim);

            maybeApplySelection();
        }

        selectionCanvas = new TMSelectionCanvas(ui, canvas, 0, 0, canvas.getCols(), canvas.getRows());
        add(selectionCanvas);
        selectionCanvas.setScale(scale);
        int dim = getScaledTileDim();
        selectionCanvas.setLocation(destX * dim, destY * dim);

        encodeSelectionWithLabel(true, "Paste");
        repaint();
    }

    public void selectAll() {
        maybeApplySelection();
        selX1 = 0;
        selY1 = 0;
        selX2 = cols - 1;
        selY2 = rows - 1;
        isSelecting = false;
        hasAreaSelection = true;
        repaint();
    }

/**
*
* Sets the bgColor to specified pixels
*
**/
    public void setBlankPixels(int bgColor,int x1,int y1,int x2,int y2)
    {
        //erases original tiles
        for (int i=y1*8; i<y2*8; i++) {
            for (int j=x1*8; j<x2*8; j++) {
                setPixel(j, i, bgColor);
            }
        }
        // re-encode the blank tiles
        for (int i=y1; i<y2; i++) {
            for (int j=x1; j<x2; j++) {
                packTile(j, i);
            }
        }
        redraw();
    }
/**
 *
 * Recreates the spcified selection
 *
 **/
    public void makeSelection(TMSelectionCanvas selection) {
        hasAreaSelection = false;
        selectionCanvas = selection;
        int dim = selectionCanvas.getScaledTileDim();
        int x1 = selectionCanvas.getX() / dim;
        int y1 = selectionCanvas.getY()/ dim;
        int w = selectionCanvas.getWidth()/ dim;
        int h = selectionCanvas.getHeight()/ dim;
        showSelection(selectionCanvas, x1,y1);

        setBlankPixels(ui.getBGColor(),x1,y1,x1+w,y1+h);
    }
/**
*
* Copies the tiles in the rectangle starting at (x1,y1) of width
* w and height h.
*
**/

    public void makeSelection(int x1, int y1, int w, int h) {
        hasAreaSelection = false;
        selectionCanvas = new TMSelectionCanvas(ui, this, x1, y1, w, h);
        showSelection(selectionCanvas, x1, y1);

        setBlankPixels(ui.getBGColor(), x1, y1, x1 + w,y1+h);
    }

/**
*
* Show selection at the specified tile grid coordinate.
*
**/

    public void showSelection(TMSelectionCanvas selectionCanvas, int x, int y) {
        this.selectionCanvas = selectionCanvas;
        add(selectionCanvas);
        selectionCanvas.setScale(scale);
        int dim = getScaledTileDim();
        selectionCanvas.setLocation(x*dim, y*dim);
        selectionCanvas.setVisible(true);
        redraw();
    }

/**
*
* Encodes the contents of the selection canvas at its current position.
*
**/
public ReversibleTileModifyAction encodeSelection()
{
   return encodeSelection(true);
}

    public ReversibleTileModifyAction encodeSelection(boolean userCanUndo) {
        return encodeSelectionWithLabel(userCanUndo, "Encode Selection");
    }

    public ReversibleTileModifyAction encodeSelectionWithLabel(boolean userCanUndo, String actionLabel) {
        int srcx = 0;
        int srcy = 0;
        int destx = selectionCanvas.getX() / getScaledTileDim();
        int desty = selectionCanvas.getY() / getScaledTileDim();

        if (destx < 0) {
            srcx = -destx;
            destx = 0;
        }
        if (desty < 0) {
            srcy = -desty;
            desty = 0;
        }

        int w = selectionCanvas.getCols() - srcx;
        int h = selectionCanvas.getRows() - srcy;
        if (destx + w > cols) {
            w = cols - destx;
        }
        if (desty + h > rows) {
            h = rows - desty;
        }

        for (int i=0; i<h; i++) {
            for (int j=0; j<w; j++) {
                tileModified(destx+j, desty+i);
            }
        }

        int srcColor;
        int srcBPP = selectionCanvas.getCodec().getBitsPerPixel();
        int destBPP = codec.getBitsPerPixel();

        TMPalette srcPalette = selectionCanvas.getPalette();
        int colorCount = codec.getColorCount();
        int colorIndex = palIndex * colorCount;
        int srcPalIndex = selectionCanvas.getPalIndex();
        int srcColorCount = selectionCanvas.getCodec().getColorCount();
        int srcColorIndex = srcPalIndex * srcColorCount;

        for (int i=0; i<h; i++) {
            for (int j=0; j<w; j++) {
                if ((srcBPP <= 8) && (destBPP <= 8)) {
                    for (int p=0; p<8; p++) {
                        for (int q=0; q<8; q++) {
                            int pixelRGB = selectionCanvas.getPixel((srcx+j)*8+q, (srcy+i)*8+p);
                            srcColor = srcPalette.indexOf(srcColorIndex, pixelRGB);
                            if (srcColor >= 0 && (colorIndex + srcColor) < palette.getSize()) {
                                setPixel((destx+j)*8+q, (desty+i)*8+p, palette.getEntryRGB(colorIndex + srcColor));
                            } else {
                                setPixel((destx+j)*8+q, (desty+i)*8+p, palette.closestMatchingEntryRGB(colorIndex, colorCount, pixelRGB));
                            }
                        }
                    }
                }
                else if (srcBPP <= 8) {
                    for (int p=0; p<8; p++) {
                        for (int q=0; q<8; q++) {
                            int pixelRGB = selectionCanvas.getPixel((srcx+j)*8+q, (srcy+i)*8+p);
                            srcColor = srcPalette.indexOf(srcColorIndex, pixelRGB);
                            if (srcColor >= 0 && srcColor < srcPalette.getSize()) {
                                setPixel((destx+j)*8+q, (desty+i)*8+p, srcPalette.getEntryRGB(srcColor));
                            } else {
                                setPixel((destx+j)*8+q, (desty+i)*8+p, pixelRGB);
                            }
                        }
                    }
                }
                else if (destBPP <= 8) {
                    for (int p=0; p<8; p++) {
                        for (int q=0; q<8; q++) {
                            srcColor = selectionCanvas.getPixel((srcx+j)*8+q, (srcy+i)*8+p);
                            setPixel((destx+j)*8+q, (desty+i)*8+p, palette.closestMatchingEntryRGB(colorIndex, colorCount, srcColor));
                        }
                    }
                }
                else {
                    for (int p=0; p<8; p++) {
                        for (int q=0; q<8; q++) {
                            srcColor = selectionCanvas.getPixel((srcx+j)*8+q, (srcy+i)*8+p);
                            setPixel((destx+j)*8+q, (desty+i)*8+p, srcColor);
                        }
                    }
                }
            }
        }

        ReversibleTileModifyAction modifiedTiles = commitDrawingOperation(actionLabel, userCanUndo);
        remove(selectionCanvas);
        return modifiedTiles;
    }

/**
*
* Applies the selection canvas at its current position
* if it is actually valid (i.e. visible).
*
**/

    public void maybeApplySelection() {
        if (hasSelection()) {
            view.addReversibleAction(
                    new ReversibleApplySelectionAction(selectionCanvas,this)
            );
        }
    }

/**
*
* Gets the canvas that is currently regarded as the selection canvas.
* If the selection canvas itself is visible, it is returned; otherwise
* the whole editor canvas is regarded as the selection and is returned.
*
**/

    private void promoteAreaSelectionToFloating() {
        if (!hasAreaSelection) return;
        int x1 = Math.min(selX1, selX2);
        int x2 = Math.max(selX1, selX2);
        int y1 = Math.min(selY1, selY2);
        int y2 = Math.max(selY1, selY2);
        makeSelection(x1, y1, x2 - x1 + 1, y2 - y1 + 1);
        view.addReversibleAction(
            new ReversibleNewSelectionAction(selectionCanvas, this)
        );
    }

    public TMTileCanvas getSelectionCanvas() {
        if (hasSelection()) {
            return selectionCanvas;
        }
        else if (hasAreaSelection) {
            promoteAreaSelectionToFloating();
            return selectionCanvas;
        }
        else {
            return this;    // editorCanvas
        }
    }

/**
*
* Gets the current drawing color for the specified mouse button.
*
**/

    private int getDrawColor(int button) {
        return (button == MouseEvent.BUTTON1) ? ui.getFGColor() : ui.getBGColor();
    }

/**
*
* Flips the current selection horizontally.
*
**/

    public void flipSelectionHorizontally() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Mirror",
                sp,
                ReversibleActionsSelectionAction.MIRROR_ACTION
            )
        );

        sp.mirror();
        sp.redraw();
    }

/**
*
* Flips the current selection vertically.
*
**/

    public void flipSelectionVertically() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Flip",
                sp,
                ReversibleActionsSelectionAction.FLIP_ACTION
            )
        );

        sp.flip();
        sp.redraw();
    }

/**
*
* Stretches the selection from the current # of columns and rows
* to the specified # of columns and rows.
*
**/

    public void stretchSelection(int cols, int rows) {
        TMTileCanvas sp = getSelectionCanvas();
        if (sp == selectionCanvas) {

            view.addReversibleAction(
                new ReversibleStretchAction(
                    selectionCanvas,
                    cols,
                    rows
                )
            );
            sp.stretchTo(cols, rows);
            sp.redraw();
        }
    }

/**
*
* Rotates the current selection clockwise.
*
**/

    public void rotateSelectionClockwise() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Rotate Right",
                sp,
                ReversibleActionsSelectionAction.ROTATERIGHT_ACTION
            )
        );

        sp.rotateRight();
        sp.redraw();
    }

/**
*
* Rotates the current selection counter-clockwise.
*
**/

    public void rotateSelectionCounterClockwise() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Rotate Left",
                sp,
                ReversibleActionsSelectionAction.ROTATELEFT_ACTION
            )
        );

        sp.rotateLeft();
        sp.redraw();
    }

/**
*
* Shifts the current selection one pixel left.
*
**/

    public void shiftSelectionLeft() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Shift Left",
                sp,
                ReversibleActionsSelectionAction.SHIFTLEFT_ACTION
            )
        );

        sp.shiftLeft();
        sp.redraw();
    }

/**
*
* Shifts the current selection one pixel right.
*
**/

    public void shiftSelectionRight() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Shift Right",
                sp,
                ReversibleActionsSelectionAction.SHIFTRIGHT_ACTION
            )
        );

        sp.shiftRight();
        sp.redraw();
    }

/**
*
* Shifts the current selection one pixel up.
*
**/

    public void shiftSelectionUp() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Shift Up",
                sp,
                ReversibleActionsSelectionAction.SHIFTUP_ACTION
            )
        );

        sp.shiftUp();
        sp.redraw();
    }

/**
*
* Shifts the current selection one pixel down.
*
**/

    public void shiftSelectionDown() {
        TMTileCanvas sp = getSelectionCanvas();

        view.addReversibleAction(
            new ReversibleActionsSelectionAction(
                "Shift Down",
                sp,
                ReversibleActionsSelectionAction.SHIFTDOWN_ACTION
            )
        );

        sp.shiftDown();
        sp.redraw();
    }

/**
*
* Sets the drawing scale (zoom).
*
**/

    public void setScale(double scale) {
        super.setScale(scale);
        if (hasSelection()) {
            selectionCanvas.setScale(scale);
            selectionCanvas.snapToGrid();
        }
    }

/**
*
* Returns whether the user is selecting a grid of tiles.
*
**/

    public boolean isSelecting() {
        return isSelecting;
    }

/**
*
* Gets the upper left column # of the selection.
*
**/

    public int getSelX1() {
        return selX1;
    }

/**
*
* Gets the upper left row # of the selection.
*
**/

    public int getSelY1() {
        return selY1;
    }

/**
*
* Gets the lower right column # of the selection.
*
**/

    public int getSelX2() {
        return selX2;
    }

/**
*
* Gets the lower right row # of the selection.
*
**/

    public int getSelY2() {
        return selY2;
    }

/**
*
* Returns whether the user is currently drawing a line.
*
**/

    public boolean isDrawingLine() {
        return isDrawingLine;
    }

/**
*
* Gets x1 coordinate of line.
*
**/

    public int getLineX1() {
        return lineX1;
    }

/**
*
* Gets y1 coordinate of line.
*
**/

    public int getLineY1() {
        return lineY1;
    }

/**
*
* Gets x2 coordinate of line.
*
**/

    public int getLineX2() {
        return lineX2;
    }

/**
*
* Gets y2 coordinate of line.
*
**/

    public int getLineY2() {
        return lineY2;
    }

/**
*
* Returns whether there is a selection present. TODO FIX
*
**/

    public boolean hasSelection() {
        return (getComponentCount() == 1);
    }

/**
*
* Sets the tile grid size.
*
**/

    public void setGridSize(int cols, int rows) {
        super.setGridSize(cols, rows);

        gridCoords = new Point[rows][cols];
        for (int i=0; i<rows; i++) {
            for (int j=0; j<cols; j++) {
                gridCoords[i][j] = new Point(j, i);
            }
        }
    }

/**
*
* Gets the view.
*
**/

    public TMView getView() {
        return view;
    }

/**
*
* Kills the view ref. (Futile attempt at getting the garbage collector to
* free the JInternalFrame.)
*
**/

    public void killViewRef() {
        view = null;
    }

/**
*
* Gets the starting offset of the data for the tile at position (x,y)
* in the grid.
*
**/

    protected int getTileBitsOffset(int x, int y) {
        int blockRowSize = blockHeight * getRowSize();
        int blockLineSize = blockWidth * getEffectiveTileSize();
        int blockSize = blockHeight * blockLineSize;

        // point relOfs to beginning of relevant block data
        int blockX = x / blockWidth;
        int blockY = y / blockHeight;
        int relOfs = (blockY * blockRowSize) + (blockX * blockSize);

        // point to tile within block
        int tileX = x % blockWidth;
        int tileY = y % blockHeight;
        if (rowInterleaved) {
            // point to relevant set of (even,odd) row-tuple
            relOfs += (tileY >> 1) * (blockLineSize << 1);
            tileX <<= 1;
            if ((mode == TileCodec.MODE_2D) && (tileX >= blockWidth)) {
                relOfs += blockLineSize;
                tileX -= blockWidth;
            }
            if ((tileY % 2) == 0) {
                // even tile (0, 2, 4, ...)
                relOfs += tileX * getTileIncrement();
            }
            else {
                // odd tile (1, 3, 5, ...)
                tileX++;
                relOfs += tileX * getTileIncrement();
            }
        }
        else {
            relOfs += (tileY * blockLineSize) + (tileX * getTileIncrement());
        }

        int absOfs = relOfs + offset;
        // range check
        int limit = 0;
        if (mode == TileCodec.MODE_1D) {
            limit = bits.length - getEffectiveTileSize();
        }
        else {
            limit = bits.length - getRowIncrement();
        }
        if (absOfs <= limit) return absOfs;
        return -1;
    }

/**
*
* Gets the stride.
*
**/

    public int getStride() {
        return (mode == TileCodec.MODE_1D) ? 0 : blockWidth-1;
    }

/**
*
* Turns the block grid on or off.
*
**/

    public void setBlockGridVisible(boolean showBlockGrid) {
        this.showBlockGrid = showBlockGrid;
    }

/**
*
* Gets the visibility status of the block grid.
*
**/

    public boolean isBlockGridVisible() {
        return showBlockGrid;
    }

/**
*
* Sets the block dimensions.
*
**/

    public void setBlockDimensions(int blockWidth, int blockHeight) {
        this.blockWidth = blockWidth;
        this.blockHeight = blockHeight;
    }

/**
*
* Gets the block width (in # of tiles).
*
**/

    public int getBlockWidth() {
        return blockWidth;
    }

/**
*
* Gets the block height (in # of tiles).
*
**/

    public int getBlockHeight() {
        return blockHeight;
    }

/**
*
* Sets row-interleaved state.
*
**/

    public void setRowInterleaveBlocks(boolean rowInterleaved) {
        this.rowInterleaved = rowInterleaved;
    }

/**
*
* Gets row-interleaved state.
*
**/

    public boolean getRowInterleaveBlocks() {
        return rowInterleaved;
    }

    public int getOffsetAtPoint(int x, int y) {
        int tileX = Math.max(0, Math.min((int)(x / scale) / tileWidth, cols - 1));
        int tileY = Math.max(0, Math.min((int)(y / scale) / tileHeight, rows - 1));

        int exactOffset = getTileBitsOffset(tileX, tileY);
        if (exactOffset >= 0) {
            return exactOffset;
        }
        return Math.max(0, offset);
    }

    @Override
    public void setTileDimensions(int w, int h) {
        this.tempPixels = new int[Math.max(1, w) * Math.max(1, h)];
        super.setTileDimensions(w, h);
    }

}