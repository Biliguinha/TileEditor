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
import tm.tilecodecs.TileCodec;
import javax.swing.*;
import java.awt.*;
import java.awt.image.*;

/**
*
* A tile canvas is a surface where a grid of atomic tiles can be rendered.
*
**/

public class TMTileCanvas extends TMPixelCanvas {

    protected int mode=TileCodec.MODE_1D;

    protected int[] pixdata = new int[8*8];

    protected int cols=0;
    protected int rows=0;

    protected TileCodec codec=null;
    protected TMPalette palette=null;
    protected int palIndex=0;

    private boolean showTileGrid=false;

    protected int tileWidth = 8;
    protected int tileHeight = 8;

    public int getTileWidth() {
        return tileWidth;
    }

    public int getTileHeight() {
        return tileHeight;
    }

    public int getScaledTileWidth() {
        return Math.max(1, (int)(scale * tileWidth));
    }

    public int getScaledTileHeight() {
        return Math.max(1, (int)(scale * tileHeight));
    }

    public void setTileDimensions(int w, int h) {
        this.tileWidth = Math.max(1, w);
        this.tileHeight = Math.max(1, h);
        this.pixdata = new int[Math.max(64, tileWidth * tileHeight)];
        if (cols > 0 && rows > 0) {
            setGridSize(cols, rows);
            setScale(scale);
            unpackPixels();
            redraw();
        }
    }

    private boolean isCustom4bppLinearReverse() {
        if (codec == null) return false;
        if (tileWidth == 8 && tileHeight == 8) return false;
        String desc = codec.getDescription().toLowerCase();
        return codec.getBitsPerPixel() == 4
            && desc.contains("linear")
            && desc.contains("reverse");
    }

    protected int getEffectiveBytesPerRow() {
        if (isCustom4bppLinearReverse()) {
            return (tileWidth + 1) / 2;
        }
        return (codec != null) ? codec.getBytesPerRow() : 0;
    }

    protected int getEffectiveTileSize() {
        if (isCustom4bppLinearReverse()) {
            return getEffectiveBytesPerRow() * tileHeight;
        }
        return (codec != null) ? codec.getTileSize() : 0;
    }

/**
*
* Creates a tile pane, with <code>bits</code> as the encoded tile data source.
*
**/

    public TMTileCanvas(byte[] bits) {
        super(bits);
        this.cols = 0;
        this.rows = 0;
    }

/**
*
* Creates a tile pane of the specified size, and with <code>bits</code>
* as the encoded tile data source.
* Doesn't work quite right?
**/

    public TMTileCanvas(byte[] bits, int cols, int rows) {
        super(bits, cols*8, rows*8);
        this.cols = cols;
        this.rows = rows;
    }

/**
*
* Sets the tile mode. This determines how tile data is interpreted.
* Valid modes are MODE_1D and MODE_2D.
*
**/

    public void setMode(int mode) {
        this.mode = mode;
    }

/**
*
* Gets the mode.
*
**/

    public int getMode() {
        return mode;
    }

/**
*
* Sets the codec that's used for decoding+encoding individual tiles.
*
**/

    public void setCodec(TileCodec codec) {
        this.codec = codec;
    }

/**
*
* Gets the tile codec.
*
**/

    public TileCodec getCodec() {
        return codec;
    }

/**
*
* Sets the palette that's used for mapping colors when bitsPerPixel <= 8.
*
**/

    public void setPalette(TMPalette palette) {
        this.palette = palette;
    }

/**
*
* Gets the palette.
*
**/

    public TMPalette getPalette() {
        return palette;
    }

/**
*
* Sets the palette index.
*
**/

    public void setPalIndex(int palIndex) {
        this.palIndex = palIndex;
    }

/**
*
* Gets the palette index.
*
**/

    public int getPalIndex() {
        return palIndex;
    }

/**
*
* Sets the size of the tile canvas.
*
**/

    public void setGridSize(int cols, int rows) {
        setCanvasSize(cols * tileWidth, rows * tileHeight);
        this.cols = cols;
        this.rows = rows;
    }

/**
*
* Encodes the specified tile. TODO
*
**/

    public void packTile(int x, int y) {
        int bitsOfs = getTileBitsOffset(x, y);
        if (bitsOfs < 0) return;

        int pixOfs = (y * tileHeight * canvasWidth) + (x * tileWidth);
        int colorCount = codec.getColorCount();
        int colorIndex = palIndex * colorCount;

        if (isCustom4bppLinearReverse() && palette != null) {
            int bpr = getEffectiveBytesPerRow();
            int byteStride = (mode == TileCodec.MODE_1D) ? bpr : bpr * cols;
            for (int p = 0; p < tileHeight; p++) {
                int rowPix = pixOfs + (p * canvasWidth);
                int rowByte = bitsOfs + (p * byteStride);
                for (int q = 0; q < tileWidth; q++) {
                    int byteIdx = rowByte + (q >> 1);
                    if (byteIdx >= 0 && byteIdx < bits.length) {
                        int idx = palette.indexOf(colorIndex, pixels[rowPix + q]) & 0x0F;
                        if ((q & 1) == 0) {
                            bits[byteIdx] = (byte)((bits[byteIdx] & 0xF0) | idx);
                        } else {
                            bits[byteIdx] = (byte)((bits[byteIdx] & 0x0F) | (idx << 4));
                        }
                    }
                }
            }
            return;
        }

        int copyW = Math.min(tileWidth, 8);
        int copyH = Math.min(tileHeight, 8);
        for (int p = 0; p < 8; p++) {
            for (int q = 0; q < 8; q++) {
                if (p < copyH && q < copyW) {
                    int argb = pixels[pixOfs + p * canvasWidth + q];
                    pixdata[p * 8 + q] = (codec.getBitsPerPixel() <= 8)
                        ? palette.indexOf(colorIndex, argb)
                        : argb;
                } else {
                    pixdata[p * 8 + q] = 0;
                }
            }
        }
        codec.encode(pixdata, bits, bitsOfs, getStride());
    }

/**
*
* Gets the number of columns in the tile grid.
*
**/

    public int getCols() {
        return cols;
    }

/**
*
* Gets the number of rows in the tile grid.
*
**/

    public int getRows() {
        return rows;
    }

/**
*
* Decodes tile data to pixel buffer.
*
**/

    public void unpackPixels() {
        if (codec == null) return;
        int colorIndex = palIndex * codec.getColorCount();
        int bpp = codec.getBitsPerPixel();
        int stride = getStride();
        boolean custom4bpp = isCustom4bppLinearReverse();
        int bpr = getEffectiveBytesPerRow();
        int byteStride = (mode == TileCodec.MODE_1D) ? bpr : bpr * cols;

        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                int bitsOfs = getTileBitsOffset(j, i);
                int basePix = (i * tileHeight * canvasWidth) + (j * tileWidth);
                if (bitsOfs >= 0) {
                    if (custom4bpp && palette != null) {
                        for (int p = 0; p < tileHeight; p++) {
                            int rowPix = basePix + (p * canvasWidth);
                            int rowByte = bitsOfs + (p * byteStride);
                            for (int q = 0; q < tileWidth; q++) {
                                int byteIdx = rowByte + (q >> 1);
                                int idx = 0;
                                if (byteIdx >= 0 && byteIdx < bits.length) {
                                    int b = bits[byteIdx] & 0xFF;
                                    idx = ((q & 1) == 0) ? (b & 0x0F) : ((b >> 4) & 0x0F);
                                }
                                pixels[rowPix + q] = palette.getEntryRGB(colorIndex + idx);
                            }
                        }
                    } else {
                        int[] decodedTile = codec.decode(bits, bitsOfs, stride);
                        for (int p = 0; p < tileHeight; p++) {
                            int rowPix = basePix + (p * canvasWidth);
                            for (int q = 0; q < tileWidth; q++) {
                                if (p < 8 && q < 8) {
                                    int val = decodedTile[p * 8 + q];
                                    pixels[rowPix + q] = ((bpp <= 8) && (palette != null))
                                        ? palette.getEntryRGB(colorIndex + val)
                                        : val;
                                } else {
                                    pixels[rowPix + q] = 0x7F7F7F;
                                }
                            }
                        }
                    }
                } else {
                    for (int p = 0; p < tileHeight; p++) {
                        int rowPix = basePix + (p * canvasWidth);
                        for (int q = 0; q < tileWidth; q++) {
                            pixels[rowPix + q] = 0x7F7F7F;
                        }
                    }
                }
            }
        }
        source.newPixels();
    }

/**
*
* Encodes tile data.
*
**/

    public void packPixels() {
        if (codec == null) return;
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                packTile(j, i);
            }
        }
    }

/**
*
* Paints tiles and grid.
*
**/

    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        // draw gridlines if necessary
        if (showTileGrid) {
            drawTileGrid(g);
        }
    }

/**
*
* Draws atomic tile grid.
*
**/

    private void drawTileGrid(Graphics g) {
        g.setColor(Color.red);     // gridline color
        // draw horizontal lines
        for (int i = 1; i < rows; i++) {
            g.fillRect(0, (int)(i * scale * tileHeight), getWidth(), 1);
        }
        // draw vertical lines
        for (int i = 1; i < cols; i++) {
            g.fillRect((int)(i * scale * tileWidth), 0, 1, getHeight());
        }
    }

/**
*
* Gets the length of a side (in pixels) in an 8x8 tile, subject to the current scaling.
*
**/

    public int getScaledTileDim() {
        return (int)(scale*8);
    }

/**
*
* Turns the tile grid on (true) or off (false).
*
**/

    public void setTileGridVisible(boolean showTileGrid) {
        this.showTileGrid = showTileGrid;
    }

/**
*
* Returns tile grid visibility.
*
**/

    public boolean isTileGridVisible() {
        return showTileGrid;
    }

/**
*
* Gets the starting offset of the data for the tile at position (x,y)
* in the grid.
*
**/

    protected int getTileBitsOffset(int x, int y) {
        int relOfs = (y * getRowSize()) + (x * getTileIncrement());
        int absOfs = relOfs + offset;
        int limit = (mode == TileCodec.MODE_1D)
            ? bits.length - getEffectiveTileSize()
            : bits.length - getRowIncrement();
        if (absOfs >= 0 && absOfs <= limit) return absOfs;
        return -1;
    }

/**
*
* Gets the size of one row of tiles.
*
**/

    public int getRowSize() {
        if (codec != null)
            return cols * getEffectiveTileSize();
        else
            return 0;
    }

/**
*
* Gets the size of one page of tiles (entire tile grid).
*
**/

    public int getPageSize() {
        if (codec != null)
            return rows * getRowSize();
        else
            return 0;
    }

/**
*
* Gets the amount to increment data offset per tile.
*
**/

    public int getTileIncrement() {
        return (mode == TileCodec.MODE_1D)
            ? getEffectiveTileSize()
            : getEffectiveBytesPerRow();
    }

/**
*
* Gets the amount to increment data offset per row.
*
**/

    public int getRowIncrement() {
        return getEffectiveTileSize() * cols;
    }

/**
*
* Gets the amount to increment data offset per page.
*
**/

    public int getPageIncrement() {
        return getRowIncrement() * rows;
    }

/**
*
* Gets the stride.
*
**/

    public int getStride() {
        return (mode == TileCodec.MODE_1D) ? 0 : cols-1;
    }

/**
*
* Stretches the canvas from current (cols,rows) to specified (cols,rows).
*
**/

    public void stretchTo(int cols, int rows) {
        // get current pixels & dimensions
        int[] pix = getPixels();
        int oldW = getCanvasWidth();
        int oldH = getCanvasHeight();

        // set new size
        setGridSize(cols, rows);
        int w = getCanvasWidth();
        int h = getCanvasHeight();

        // create buffer to hold tile data
        byte[] selbits = new byte[cols * rows * codec.getTileSize()];
        setBits(selbits);

        // calculate step size for each dimension
        double stepX = (double)oldW / (double)w;
        double stepY = (double)oldH / (double)h;

        // stretch the old image onto the new canvas
        double x;
        double y=0;
        for (int i=0; i<h; i++) {
            x=0;
            for (int j=0; j<w; j++) {
                int p = pix[(((int)y)*oldW)+(int)x];
                setPixel(j, i, p);
                x += stepX;
            }
            y += stepY;
        }
        packPixels();
    }

/**
*
* Rotates the grid of tiles 90 degrees left (counter-clockwise).
*
**/

    public void rotateLeft() {
        int[] pix = getPixels();
        setGridSize(rows, cols);
        int ofs = 0;
        for (int i=0; i<canvasWidth; i++) {
            for (int j=canvasHeight-1; j>=0; j--) {
                setPixel(i, j, pix[ofs++]);
            }
        }
        packPixels();
        setScale(scale);
    }

/**
*
* Rotates the grid of tiles 90 degrees right (clockwise).
*
**/

    public void rotateRight() {
        int[] pix = getPixels();
        setGridSize(rows, cols);
        int ofs = 0;
        for (int i=canvasWidth-1; i>=0; i--) {
            for (int j=0; j<canvasHeight; j++) {
                setPixel(i, j, pix[ofs++]);
            }
        }
        packPixels();
        setScale(scale);
    }

/**
*
* Copies a tile.
*
**/

    public void copyTile(byte[] from, byte[] to, int offsetFrom, int offsetTo, int strideFrom, int strideTo, int bytesPerRow) {
        for (int i=0; i<8; i++) {
            // copy one row
            for (int j=0; j<bytesPerRow; j++) {
                to[offsetTo++] = from[offsetFrom++];
            }
            offsetFrom += strideFrom;
            offsetTo += strideTo;
        }
    }

}