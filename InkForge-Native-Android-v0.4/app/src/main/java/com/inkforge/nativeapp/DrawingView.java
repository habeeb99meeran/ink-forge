package com.inkforge.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.HashMap;
import java.util.ArrayList;

public class DrawingView extends View {
    public interface Listener { void onChanged(); }
    public interface TextRequestListener { void onTextRequested(float x, float y, boolean sticky); }

    public static final float PAGE_W = 1240f;
    public static final float PAGE_H = 1754f;
    private InkModel.Page page;
    private InkModel.Element currentElement;
    private InkModel.Element selectedElement;
    private final ArrayList<InkModel.Element> selectedElements = new ArrayList<>();
    private Bitmap committedBitmap;
    private Canvas committedCanvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final HashMap<String, Bitmap> imageCache = new HashMap<>();
    private Listener listener;
    private TextRequestListener textListener;

    private String tool = "Ballpoint";
    private String color = "#111111";
    private String fillColor = "#00000000";
    private float width = 4f;
    private float opacity = 1f;
    private String activeLayerId = "base";

    private float scale = 0.58f;
    private float panX = 80f;
    private float panY = 40f;
    private float lastTouchX, lastTouchY;
    private float lastPageX, lastPageY;
    private boolean panning = false;
    private boolean movingSelection = false;
    private boolean viewLocked = false;
    private int activePointerId = -1;
    private String activeAudioClipId = "";
    private long activeAudioStartMs = 0L;
    private boolean audioCapture = false;
    private final ScaleGestureDetector scaleDetector;

    public DrawingView(Context context) { this(context, null); }
    public DrawingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setFocusable(true);
        setFocusableInTouchMode(true);
        linePaint.setColor(Color.rgb(217, 221, 226));
        linePaint.setStrokeWidth(1f);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                if (viewLocked) return false;
                float oldScale = scale;
                scale = clamp(scale * detector.getScaleFactor(), 0.20f, 4.0f);
                float focusX = detector.getFocusX();
                float focusY = detector.getFocusY();
                panX = focusX - ((focusX - panX) / oldScale) * scale;
                panY = focusY - ((focusY - panY) / oldScale) * scale;
                invalidate();
                return true;
            }
        });
    }

    public void setListener(Listener listener) { this.listener = listener; }
    public void setTextRequestListener(TextRequestListener l) { this.textListener = l; }
    public void setTool(String tool) { this.tool = tool; if (!"Select".equals(tool) && !"Lasso".equals(tool)) { selectedElement = null; selectedElements.clear(); } invalidate(); }
    public void setPen(String color, float width, float opacity) { this.color = color; this.width = width; this.opacity = opacity; }
    public void setFillColor(String fillColor) { this.fillColor = fillColor; }
    public void setActiveLayer(String layerId) { this.activeLayerId = layerId == null ? "base" : layerId; }
    public void setViewLocked(boolean locked) { this.viewLocked = locked; }
    public void setAudioCapture(String clipId, long startMs, boolean active) { this.activeAudioClipId = clipId == null ? "" : clipId; this.activeAudioStartMs = startMs; this.audioCapture = active; }
    public int getSelectionCount() { return selectedElements.size(); }
    public float getZoomPercent() { return scale * 100f; }
    public void zoomIn() { zoomAroundCenter(1.15f); }
    public void zoomOut() { zoomAroundCenter(1f / 1.15f); }
    public Bitmap renderPageBitmap() {
        Bitmap bmp = Bitmap.createBitmap((int)PAGE_W, (int)PAGE_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        drawPageContents(c, false);
        return bmp;
    }
    public void fitPage() {
        if (getWidth() == 0 || getHeight() == 0) return;
        float sx = (getWidth() - 72f) / PAGE_W;
        float sy = (getHeight() - 72f) / PAGE_H;
        scale = clamp(Math.min(sx, sy), 0.20f, 2.2f);
        panX = (getWidth() - PAGE_W * scale) / 2f;
        panY = (getHeight() - PAGE_H * scale) / 2f;
        invalidate();
    }
    public void setPage(InkModel.Page page) {
        this.page = page;
        if (page != null) activeLayerId = page.activeLayerId;
        selectedElement = null; selectedElements.clear();
        imageCache.clear();
        buildBitmap();
        invalidate();
    }
    public void undo() {
        if (page != null && !page.elements.isEmpty()) {
            page.elements.remove(page.elements.size() - 1);
            page.updatedAt = System.currentTimeMillis();
            selectedElement = null; selectedElements.clear();
            buildBitmap();
            invalidate();
            if (listener != null) listener.onChanged();
        }
    }
    public void clearPage() {
        if (page != null) {
            page.elements.clear();
            page.updatedAt = System.currentTimeMillis();
            selectedElement = null; selectedElements.clear();
            buildBitmap();
            invalidate();
            if (listener != null) listener.onChanged();
        }
    }
    public void addTextElement(float x, float y, String text, boolean sticky) {
        if (page == null || text == null || text.trim().isEmpty()) return;
        InkModel.Element e = new InkModel.Element(sticky ? "sticky" : "text");
        e.layerId = activeLayerId;
        e.tool = sticky ? "Sticky" : "Text";
        e.color = sticky ? "#111827" : color;
        e.fillColor = sticky ? "#fff4a8" : "#00000000";
        e.width = width; e.opacity = opacity; e.text = text.trim();
        e.x1 = x; e.y1 = y; e.x2 = x + (sticky ? 310 : 260); e.y2 = y + (sticky ? 180 : 80);
        page.elements.add(e); page.updatedAt = System.currentTimeMillis();
        buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void addImageElement(String base64, String mimeType) {
        if (page == null || base64 == null || base64.isEmpty()) return;
        InkModel.Element e = new InkModel.Element("image");
        e.layerId = activeLayerId; e.tool = "Image"; e.mimeType = mimeType == null ? "image/*" : mimeType; e.base64Data = base64;
        float w = 460f, h = 320f;
        e.x1 = (PAGE_W - w) / 2f; e.y1 = (PAGE_H - h) / 2f; e.x2 = e.x1 + w; e.y2 = e.y1 + h;
        page.elements.add(e); page.updatedAt = System.currentTimeMillis();
        buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void addImageElementFullPage(String base64, String mimeType, String layerId) {
        if (page == null || base64 == null || base64.isEmpty()) return;
        InkModel.Element e = new InkModel.Element("image");
        e.layerId = layerId == null ? activeLayerId : layerId; e.tool = "PDF Background"; e.mimeType = mimeType == null ? "image/png" : mimeType; e.base64Data = base64;
        e.x1 = 0; e.y1 = 0; e.x2 = PAGE_W; e.y2 = PAGE_H;
        page.elements.add(e); page.updatedAt = System.currentTimeMillis();
        buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }

    private void zoomAroundCenter(float factor) {
        float old = scale;
        scale = clamp(scale * factor, 0.20f, 4f);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        panX = cx - ((cx - panX) / old) * scale;
        panY = cy - ((cy - panY) / old) * scale;
        invalidate();
    }

    private boolean isLayerVisible(String id) {
        if (page == null) return true;
        for (InkModel.Layer l: page.layers) if (l.id.equals(id)) return l.visible;
        return true;
    }
    private boolean isLayerLocked(String id) {
        if (page == null) return false;
        for (InkModel.Layer l: page.layers) if (l.id.equals(id)) return l.locked;
        return false;
    }

    private void buildBitmap() {
        committedBitmap = Bitmap.createBitmap((int)PAGE_W, (int)PAGE_H, Bitmap.Config.ARGB_8888);
        committedCanvas = new Canvas(committedBitmap);
        committedCanvas.drawColor(Color.TRANSPARENT);
        if (page != null) for (InkModel.Element e : page.elements) {
            if (isSelected(e)) continue;
            if (isLayerVisible(e.layerId)) drawElement(committedCanvas, e, false);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (oldw == 0 && oldh == 0) fitPage();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.rgb(238, 238, 232));
        canvas.save();
        canvas.translate(panX, panY);
        canvas.scale(scale, scale);
        drawPageContents(canvas, true);
        canvas.restore();
    }

    private void drawPageContents(Canvas canvas, boolean includeLive) {
        int bg = Color.WHITE;
        try { if (page != null) bg = Color.parseColor(page.backgroundColor); } catch(Exception ignored) {}
        Paint pageBg = new Paint(Paint.ANTI_ALIAS_FLAG); pageBg.setColor(bg); pageBg.setStyle(Paint.Style.FILL);
        canvas.drawRect(0, 0, PAGE_W, PAGE_H, pageBg);
        drawTemplate(canvas);
        if (includeLive && committedBitmap != null) canvas.drawBitmap(committedBitmap, 0, 0, null);
        if (!includeLive && page != null) {
            for (InkModel.Element e: page.elements) if (isLayerVisible(e.layerId)) drawElement(canvas, e, false);
        }
        if (includeLive && selectedElement != null && isLayerVisible(selectedElement.layerId)) drawElement(canvas, selectedElement, false);
        if (includeLive && currentElement != null) drawElement(canvas, currentElement, true);
        if (includeLive) { for (InkModel.Element se: selectedElements) drawSelection(canvas, se.bounds()); if (selectedElement != null && !selectedElements.contains(selectedElement)) drawSelection(canvas, selectedElement.bounds()); }
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG); border.setColor(Color.rgb(180, 180, 180)); border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(2f / Math.max(scale, .01f));
        canvas.drawRect(0, 0, PAGE_W, PAGE_H, border);
    }

    private void drawTemplate(Canvas canvas) {
        String template = page == null ? "Ruled" : page.template;
        int lineColor = Color.rgb(220, 225, 232);
        try { if (page != null) lineColor = Color.parseColor(page.lineColor); } catch(Exception ignored) {}
        linePaint.setColor(lineColor);
        linePaint.setStrokeWidth(1f);
        linePaint.setAlpha(255);
        if ("Grid".equals(template) || "Graph".equals(template)) {
            for (float x=60; x<PAGE_W; x+=42) canvas.drawLine(x, 0, x, PAGE_H, linePaint);
            for (float y=60; y<PAGE_H; y+=42) canvas.drawLine(0, y, PAGE_W, y, linePaint);
        } else if ("Dotted".equals(template)) {
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG); dot.setColor(lineColor);
            for (float x=60; x<PAGE_W; x+=42) for (float y=60; y<PAGE_H; y+=42) canvas.drawCircle(x, y, 2.2f, dot);
        } else if ("Three-line".equals(template)) {
            for (float y=90; y<PAGE_H; y+=72) {
                linePaint.setAlpha(255); linePaint.setStrokeWidth(1.3f); canvas.drawLine(80, y, PAGE_W-80, y, linePaint);
                linePaint.setAlpha(110); linePaint.setStrokeWidth(1f); canvas.drawLine(80, y+24, PAGE_W-80, y+24, linePaint);
                linePaint.setAlpha(255); linePaint.setStrokeWidth(2f); canvas.drawLine(80, y+48, PAGE_W-80, y+48, linePaint);
            }
        } else if ("Cornell".equals(template)) {
            for (float y=150; y<PAGE_H-120; y+=54) canvas.drawLine(90, y, PAGE_W-70, y, linePaint);
            Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG); accent.setColor(Color.rgb(245, 180, 180)); accent.setStrokeWidth(2f);
            canvas.drawLine(360, 0, 360, PAGE_H-150, accent); canvas.drawLine(0, PAGE_H-150, PAGE_W, PAGE_H-150, accent);
        } else if ("Planner".equals(template)) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(lineColor); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2f);
            float margin = 80, top = 110, w = (PAGE_W - margin*2) / 7f, h = 210;
            for (int i=0; i<7; i++) canvas.drawRect(margin + i*w, top, margin + (i+1)*w, top+h, p);
            for (float y=top+h+70; y<PAGE_H-90; y+=54) canvas.drawLine(margin, y, PAGE_W-margin, y, linePaint);
        } else if ("Music".equals(template)) {
            for (float y=90; y<PAGE_H; y+=130) for (int i=0;i<5;i++) canvas.drawLine(80, y+i*14, PAGE_W-80, y+i*14, linePaint);
        } else if ("Plain".equals(template)) {
            return;
        } else {
            for (float y=100; y<PAGE_H; y+=54) canvas.drawLine(90, y, PAGE_W-70, y, linePaint);
            Paint margin = new Paint(Paint.ANTI_ALIAS_FLAG); margin.setColor(Color.rgb(246, 170, 170)); margin.setStrokeWidth(2f);
            canvas.drawLine(90, 0, 90, PAGE_H, margin);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        boolean hasStylus = false;
        for (int i=0; i<event.getPointerCount(); i++) {
            int type = event.getToolType(i);
            if (type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER) hasStylus = true;
        }
        if (!hasStylus && event.getPointerCount() >= 2) {
            scaleDetector.onTouchEvent(event);
            return true;
        }
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        int pointerType = event.getToolType(index);
        boolean stylusAction = pointerType == MotionEvent.TOOL_TYPE_STYLUS || pointerType == MotionEvent.TOOL_TYPE_ERASER;

        if (!hasStylus && event.getPointerCount() == 1) return handleTouchPan(event);
        if (!stylusAction && activePointerId == -1) return true;

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (stylusAction && activePointerId == -1) startAction(event, index, pointerType == MotionEvent.TOOL_TYPE_ERASER);
                break;
            case MotionEvent.ACTION_MOVE:
                if (activePointerId != -1) {
                    int pi = event.findPointerIndex(activePointerId);
                    if (pi >= 0) appendMove(event, pi);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (event.getPointerId(index) == activePointerId) finishAction();
                break;
        }
        return true;
    }

    private boolean handleTouchPan(MotionEvent event) {
        if (viewLocked) return true;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                panning = true; lastTouchX = event.getX(); lastTouchY = event.getY(); return true;
            case MotionEvent.ACTION_MOVE:
                if (panning) {
                    float x = event.getX(), y = event.getY(); panX += x - lastTouchX; panY += y - lastTouchY; lastTouchX = x; lastTouchY = y; invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                panning = false; return true;
        }
        return true;
    }

    private void startAction(MotionEvent event, int index, boolean hardwareEraser) {
        if (page == null) return;
        activePointerId = event.getPointerId(index);
        String effectiveTool = hardwareEraser ? "Eraser" : tool;
        float[] xy = screenToPage(event.getX(index), event.getY(index));
        lastPageX = xy[0]; lastPageY = xy[1];
        if ("Eraser".equals(effectiveTool)) { eraseAt(xy[0], xy[1]); return; }
        if ("Text".equals(effectiveTool) || "Sticky".equals(effectiveTool)) {
            activePointerId = -1;
            if (textListener != null) textListener.onTextRequested(xy[0], xy[1], "Sticky".equals(effectiveTool));
            return;
        }
        if ("Select".equals(effectiveTool)) {
            selectedElement = hitTest(xy[0], xy[1]);
            selectElementOrGroup(selectedElement);
            movingSelection = !selectedElements.isEmpty() && !isSelectionLocked();
            buildBitmap(); invalidate(); return;
        }
        if ("Lasso".equals(effectiveTool)) {
            if (!selectedElements.isEmpty() && selectionBounds().contains(xy[0], xy[1])) {
                movingSelection = !isSelectionLocked();
                buildBitmap(); invalidate(); return;
            }
            currentElement = new InkModel.Element("lasso");
            currentElement.tool = "Lasso"; currentElement.color = "#2563eb"; currentElement.width = 2f; currentElement.opacity = 1f;
            currentElement.points.add(new InkModel.Point(xy[0], xy[1], 1f, System.currentTimeMillis()));
            invalidate(); return;
        }
        currentElement = createElementForTool(effectiveTool, xy[0], xy[1]);
        if ("stroke".equals(currentElement.kind)) currentElement.points.add(new InkModel.Point(xy[0], xy[1], normalizePressure(event.getPressure(index)), System.currentTimeMillis()));
        invalidate();
    }

    private InkModel.Element createElementForTool(String t, float x, float y) {
        InkModel.Element e = new InkModel.Element(isShapeTool(t) ? "shape" : "stroke");
        e.layerId = activeLayerId; e.tool = t; e.color = color; e.fillColor = fillColor; e.width = width; e.opacity = opacityForTool(t);
        e.shapeType = "Compass".equals(t) ? "Circle" : t; e.x1 = x; e.y1 = y; e.x2 = x; e.y2 = y; if (audioCapture && !activeAudioClipId.isEmpty()) { e.audioClipId = activeAudioClipId; e.audioStartMs = Math.max(0, System.currentTimeMillis() - activeAudioStartMs); } return e;
    }

    private void appendMove(MotionEvent event, int index) {
        float[] xy;
        if (currentElement == null) {
            xy = screenToPage(event.getX(index), event.getY(index));
            if ("Eraser".equals(tool)) eraseAt(xy[0], xy[1]);
            else if (movingSelection && selectedElement != null) moveSelection(xy[0], xy[1]);
            return;
        }
        int history = event.getHistorySize();
        for (int h=0; h<history; h++) {
            xy = screenToPage(event.getHistoricalX(index, h), event.getHistoricalY(index, h));
            if ("stroke".equals(currentElement.kind) || "lasso".equals(currentElement.kind)) addPointIfFarEnough(currentElement, xy[0], xy[1], normalizePressure(event.getHistoricalPressure(index, h)));
        }
        xy = screenToPage(event.getX(index), event.getY(index));
        if ("stroke".equals(currentElement.kind) || "lasso".equals(currentElement.kind)) addPointIfFarEnough(currentElement, xy[0], xy[1], normalizePressure(event.getPressure(index)));
        else { currentElement.x2 = xy[0]; currentElement.y2 = xy[1]; }
        invalidate();
    }

    private void moveSelection(float x, float y) {
        float dx = x - lastPageX, dy = y - lastPageY;
        if (!selectedElements.isEmpty()) for (InkModel.Element e: selectedElements) translate(e, dx, dy);
        else translate(selectedElement, dx, dy);
        lastPageX = x; lastPageY = y;
        if (page != null) page.updatedAt = System.currentTimeMillis();
        invalidate();
    }

    private void finishAction() {
        if (movingSelection) {
            movingSelection = false; activePointerId = -1; buildBitmap(); invalidate(); if (listener != null) listener.onChanged(); return;
        }
        if (currentElement != null && page != null) {
            if ("lasso".equals(currentElement.kind)) {
                selectByLasso(currentElement);
                buildBitmap();
            } else {
                boolean valid = !"stroke".equals(currentElement.kind) || currentElement.points.size() > 1;
                if (valid) {
                    if (audioCapture && !activeAudioClipId.isEmpty()) currentElement.audioEndMs = Math.max(currentElement.audioStartMs, System.currentTimeMillis() - activeAudioStartMs);
                    page.elements.add(currentElement); page.updatedAt = System.currentTimeMillis();
                    if (committedCanvas != null) drawElement(committedCanvas, currentElement, false);
                    if (listener != null) listener.onChanged();
                }
            }
        }
        currentElement = null; activePointerId = -1; invalidate();
    }

    private void eraseAt(float x, float y) {
        if (page == null) return;
        float radius = Math.max(18f, width * 3f);
        boolean removed = false;
        for (int i=page.elements.size()-1; i>=0; i--) {
            InkModel.Element e = page.elements.get(i);
            if (isLayerLocked(e.layerId)) continue;
            if ("stroke".equals(e.kind)) {
                for (InkModel.Point p : e.points) { float dx = p.x - x, dy = p.y - y; if (dx*dx + dy*dy <= radius*radius) { page.elements.remove(i); removed = true; break; } }
            } else if (e.bounds().contains(x, y)) { page.elements.remove(i); removed = true; }
        }
        if (removed) { page.updatedAt = System.currentTimeMillis(); selectedElement = null; selectedElements.clear(); buildBitmap(); if (listener != null) listener.onChanged(); }
        invalidate();
    }

    private void addPointIfFarEnough(InkModel.Element s, float x, float y, float pressure) {
        if (s.points.isEmpty()) { s.points.add(new InkModel.Point(x, y, pressure, System.currentTimeMillis())); return; }
        InkModel.Point last = s.points.get(s.points.size()-1);
        float dx = x-last.x, dy = y-last.y;
        if (dx*dx + dy*dy >= 0.8f) s.points.add(new InkModel.Point(x, y, pressure, System.currentTimeMillis()));
    }


    private boolean isSelected(InkModel.Element e) { return e != null && (e == selectedElement || selectedElements.contains(e)); }
    private boolean isSelectionLocked() { for (InkModel.Element e: selectedElements) if (isLayerLocked(e.layerId)) return true; return false; }
    private void selectElementOrGroup(InkModel.Element e) {
        selectedElements.clear(); selectedElement = e;
        if (e == null) return;
        if (e.groupId != null && !e.groupId.isEmpty() && page != null) {
            for (InkModel.Element item: page.elements) if (e.groupId.equals(item.groupId)) selectedElements.add(item);
        } else selectedElements.add(e);
    }
    private RectF selectionBounds() {
        if (selectedElements.isEmpty()) return new RectF();
        RectF r = new RectF(selectedElements.get(0).bounds());
        for (int i=1;i<selectedElements.size();i++) r.union(selectedElements.get(i).bounds());
        return r;
    }
    private void selectByLasso(InkModel.Element lasso) {
        selectedElements.clear(); selectedElement = null;
        if (page == null || lasso.points.size() < 3) return;
        for (InkModel.Element e: page.elements) {
            if ("image".equals(e.kind) && "PDF Background".equals(e.tool)) continue;
            if (!isLayerVisible(e.layerId) || isLayerLocked(e.layerId)) continue;
            RectF b = e.bounds();
            if (pointInPolygon((b.left+b.right)/2f, (b.top+b.bottom)/2f, lasso.points)) selectedElements.add(e);
        }
        if (!selectedElements.isEmpty()) selectedElement = selectedElements.get(0);
    }
    private boolean pointInPolygon(float x, float y, ArrayList<InkModel.Point> poly) {
        boolean inside = false;
        for (int i=0, j=poly.size()-1; i<poly.size(); j=i++) {
            InkModel.Point pi = poly.get(i), pj = poly.get(j);
            if (((pi.y > y) != (pj.y > y)) && (x < (pj.x-pi.x) * (y-pi.y) / ((pj.y-pi.y) == 0 ? 0.0001f : (pj.y-pi.y)) + pi.x)) inside = !inside;
        }
        return inside;
    }
    private InkModel.Element hitTest(float x, float y) {
        if (page == null) return null;
        for (int i=page.elements.size()-1; i>=0; i--) {
            InkModel.Element e = page.elements.get(i);
            if (!isLayerVisible(e.layerId)) continue;
            RectF b = e.bounds(); b.inset(-18f, -18f);
            if (b.contains(x, y)) return e;
        }
        return null;
    }
    private void translate(InkModel.Element e, float dx, float dy) {
        if (e == null) return;
        e.x1 += dx; e.x2 += dx; e.y1 += dy; e.y2 += dy;
        for (InkModel.Point p: e.points) { p.x += dx; p.y += dy; }
        e.updatedAt = System.currentTimeMillis();
    }

    private boolean isShapeTool(String t) {
        return "Line".equals(t) || "Arrow".equals(t) || "Rectangle".equals(t) || "Ellipse".equals(t) || "Circle".equals(t) || "Compass".equals(t) || "Triangle".equals(t) || "Diamond".equals(t) || "Flowchart".equals(t) || "Connector".equals(t);
    }

    public void groupSelection() {
        if (selectedElements.size() < 2) return;
        String gid = InkModel.id(); for (InkModel.Element e: selectedElements) { e.groupId = gid; e.updatedAt = System.currentTimeMillis(); }
        if (page != null) page.updatedAt = System.currentTimeMillis(); buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void ungroupSelection() {
        if (selectedElements.isEmpty()) return; for (InkModel.Element e: selectedElements) { e.groupId = ""; e.updatedAt = System.currentTimeMillis(); }
        if (page != null) page.updatedAt = System.currentTimeMillis(); buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void alignSelection(String mode) {
        if (selectedElements.size() < 2) return; RectF b = selectionBounds();
        for (InkModel.Element e: selectedElements) { RectF r = e.bounds(); if ("left".equals(mode)) translate(e, b.left - r.left, 0); else if ("top".equals(mode)) translate(e, 0, b.top - r.top); else if ("right".equals(mode)) translate(e, b.right - r.right, 0); else if ("bottom".equals(mode)) translate(e, 0, b.bottom - r.bottom); }
        if (page != null) page.updatedAt = System.currentTimeMillis(); buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void distributeSelectionHorizontally() {
        if (selectedElements.size() < 3) return;
        selectedElements.sort((a,b) -> Float.compare(a.bounds().centerX(), b.bounds().centerX()));
        float left = selectedElements.get(0).bounds().centerX(), right = selectedElements.get(selectedElements.size()-1).bounds().centerX();
        float gap = (right-left)/(selectedElements.size()-1);
        for (int i=1;i<selectedElements.size()-1;i++) { RectF r = selectedElements.get(i).bounds(); translate(selectedElements.get(i), left + gap*i - r.centerX(), 0); }
        if (page != null) page.updatedAt = System.currentTimeMillis(); buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    public void addCompassCircle() {
        if (page == null) return; InkModel.Element e = new InkModel.Element("shape"); e.layerId = activeLayerId; e.tool = "Compass"; e.shapeType = "Circle"; e.color = color; e.fillColor = "#00000000"; e.width = width; e.opacity = 1f;
        float r = 170f; e.x1 = PAGE_W/2f - r; e.y1 = PAGE_H/2f - r; e.x2 = PAGE_W/2f + r; e.y2 = PAGE_H/2f + r; page.elements.add(e); page.updatedAt = System.currentTimeMillis(); buildBitmap(); invalidate(); if (listener != null) listener.onChanged();
    }
    private float[] screenToPage(float sx, float sy) { return new float[]{ (sx - panX) / scale, (sy - panY) / scale }; }
    private float normalizePressure(float p) { return clamp(p <= 0 ? 0.55f : p, 0.10f, 1.0f); }
    private float opacityForTool(String tool) {
        if ("Highlighter".equals(tool)) return 0.28f;
        if ("Marker".equals(tool)) return 0.72f;
        if ("Pencil".equals(tool)) return Math.min(opacity, 0.62f);
        if ("Charcoal".equals(tool)) return Math.min(opacity, 0.55f);
        return opacity;
    }

    private void drawElement(Canvas canvas, InkModel.Element e, boolean live) {
        if ("stroke".equals(e.kind)) drawStroke(canvas, e);
        else if ("shape".equals(e.kind)) drawShape(canvas, e);
        else if ("text".equals(e.kind) || "sticky".equals(e.kind)) drawTextBox(canvas, e);
        else if ("image".equals(e.kind)) drawImage(canvas, e);
        else if ("lasso".equals(e.kind)) drawLasso(canvas, e);
    }

    private void configureStrokePaint(InkModel.Element s) {
        paint.reset(); paint.setAntiAlias(true); paint.setDither(true); paint.setStyle(Paint.Style.STROKE); paint.setStrokeJoin(Paint.Join.ROUND); paint.setStrokeCap(Paint.Cap.ROUND);
        int c; try { c = Color.parseColor(s.color); } catch (Exception e) { c = Color.BLACK; }
        int alpha = (int)(255f * clamp(s.opacity, 0.05f, 1f)); paint.setColor((c & 0x00ffffff) | (alpha << 24)); paint.setStrokeWidth(toolWidth(s, averagePressure(s)));
        if ("Calligraphy".equals(s.tool)) paint.setStrokeCap(Paint.Cap.SQUARE);
        if ("Dashed".equals(s.tool)) paint.setPathEffect(new DashPathEffect(new float[]{28f, 18f}, 0));
        if ("Dotted".equals(s.tool)) paint.setPathEffect(new DashPathEffect(new float[]{1f, Math.max(10f, s.width * 2f)}, 0));
    }
    private void drawStroke(Canvas canvas, InkModel.Element s) {
        if (s.points.size() < 2) return;
        configureStrokePaint(s);
        if ("Neon".equals(s.tool)) { Paint glow = new Paint(paint); glow.setStrokeWidth(paint.getStrokeWidth() * 2.8f); glow.setAlpha(85); glow.setMaskFilter(new BlurMaskFilter(18, BlurMaskFilter.Blur.NORMAL)); canvas.drawPath(pathFor(s), glow); }
        if ("Pencil".equals(s.tool) || "Charcoal".equals(s.tool)) paint.setAlpha(Math.min(paint.getAlpha(), "Charcoal".equals(s.tool) ? 145 : 160));
        canvas.drawPath(pathFor(s), paint);
    }
    private void drawShape(Canvas canvas, InkModel.Element e) {
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeCap(Paint.Cap.ROUND); stroke.setStrokeJoin(Paint.Join.ROUND); stroke.setStrokeWidth(Math.max(1f, e.width));
        try { stroke.setColor(Color.parseColor(e.color)); } catch(Exception ex) { stroke.setColor(Color.BLACK); }
        stroke.setAlpha((int)(255 * clamp(e.opacity, 0.05f, 1f)));
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG); fill.setStyle(Paint.Style.FILL); boolean hasFill = false;
        try { int fc = Color.parseColor(e.fillColor); fill.setColor(fc); hasFill = Color.alpha(fc) > 0; } catch(Exception ignored) {}
        RectF r = e.bounds();
        Path path = new Path();
        if ("Line".equals(e.shapeType) || "Connector".equals(e.shapeType)) canvas.drawLine(e.x1, e.y1, e.x2, e.y2, stroke);
        else if ("Arrow".equals(e.shapeType)) { canvas.drawLine(e.x1, e.y1, e.x2, e.y2, stroke); drawArrowHead(canvas, e.x1, e.y1, e.x2, e.y2, stroke); }
        else if ("Rectangle".equals(e.shapeType) || "Flowchart".equals(e.shapeType)) { if (hasFill) canvas.drawRoundRect(r, 18, 18, fill); canvas.drawRoundRect(r, "Flowchart".equals(e.shapeType)?18:0, "Flowchart".equals(e.shapeType)?18:0, stroke); }
        else if ("Ellipse".equals(e.shapeType)) { if (hasFill) canvas.drawOval(r, fill); canvas.drawOval(r, stroke); }
        else if ("Circle".equals(e.shapeType)) { float rad = Math.min(r.width(), r.height()) / 2f; float cx = (e.x1 + e.x2)/2f, cy = (e.y1 + e.y2)/2f; if (hasFill) canvas.drawCircle(cx, cy, rad, fill); canvas.drawCircle(cx, cy, rad, stroke); }
        else if ("Triangle".equals(e.shapeType)) { path.moveTo((r.left+r.right)/2f, r.top); path.lineTo(r.right, r.bottom); path.lineTo(r.left, r.bottom); path.close(); if (hasFill) canvas.drawPath(path, fill); canvas.drawPath(path, stroke); }
        else if ("Diamond".equals(e.shapeType)) { path.moveTo((r.left+r.right)/2f, r.top); path.lineTo(r.right, (r.top+r.bottom)/2f); path.lineTo((r.left+r.right)/2f, r.bottom); path.lineTo(r.left, (r.top+r.bottom)/2f); path.close(); if (hasFill) canvas.drawPath(path, fill); canvas.drawPath(path, stroke); }
    }
    private void drawArrowHead(Canvas c, float x1, float y1, float x2, float y2, Paint p) {
        double ang = Math.atan2(y2-y1, x2-x1); float len = 28f;
        float ax = x2 - (float)(Math.cos(ang - Math.PI/7) * len); float ay = y2 - (float)(Math.sin(ang - Math.PI/7) * len);
        float bx = x2 - (float)(Math.cos(ang + Math.PI/7) * len); float by = y2 - (float)(Math.sin(ang + Math.PI/7) * len);
        Path path = new Path(); path.moveTo(x2, y2); path.lineTo(ax, ay); path.moveTo(x2, y2); path.lineTo(bx, by); c.drawPath(path, p);
    }
    private void drawTextBox(Canvas canvas, InkModel.Element e) {
        RectF r = e.bounds();
        if ("sticky".equals(e.kind)) { Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG); try { bg.setColor(Color.parseColor(e.fillColor)); } catch(Exception ex) { bg.setColor(Color.rgb(255,244,168)); } canvas.drawRoundRect(r, 14, 14, bg); Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG); shadow.setColor(Color.argb(80, 0,0,0)); shadow.setStyle(Paint.Style.STROKE); shadow.setStrokeWidth(2f); canvas.drawRoundRect(r, 14, 14, shadow); }
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); try { tp.setColor(Color.parseColor(e.color)); } catch(Exception ex) { tp.setColor(Color.BLACK); } tp.setTextSize("sticky".equals(e.kind) ? 31f : Math.max(28f, e.width * 5f));
        float x = r.left + 18, y = r.top + 42;
        String[] words = e.text.split(" "); StringBuilder line = new StringBuilder();
        for (String w: words) {
            String test = line.length() == 0 ? w : line + " " + w;
            if (tp.measureText(test) > r.width() - 32 && line.length() > 0) { canvas.drawText(line.toString(), x, y, tp); y += tp.getTextSize() * 1.25f; line = new StringBuilder(w); }
            else line = new StringBuilder(test);
        }
        if (line.length() > 0) canvas.drawText(line.toString(), x, y, tp);
    }
    private void drawImage(Canvas canvas, InkModel.Element e) {
        Bitmap bmp = imageCache.get(e.id);
        if (bmp == null && e.base64Data != null && !e.base64Data.isEmpty()) {
            try { byte[] data = Base64.decode(e.base64Data, Base64.DEFAULT); bmp = BitmapFactory.decodeByteArray(data, 0, data.length); if (bmp != null) imageCache.put(e.id, bmp); } catch(Exception ignored) {}
        }
        if (bmp != null) canvas.drawBitmap(bmp, null, e.bounds(), null);
        else { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.LTGRAY); p.setStyle(Paint.Style.FILL); canvas.drawRect(e.bounds(), p); }
    }
    private void drawLasso(Canvas canvas, InkModel.Element e) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.rgb(37,99,235)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f / Math.max(scale, .01f)); p.setPathEffect(new DashPathEffect(new float[]{10,8}, 0));
        canvas.drawPath(pathFor(e), p);
    }
    private void drawSelection(Canvas canvas, RectF r) {
        Paint sel = new Paint(Paint.ANTI_ALIAS_FLAG); sel.setColor(Color.rgb(37,99,235)); sel.setStyle(Paint.Style.STROKE); sel.setStrokeWidth(3f / Math.max(scale, .01f)); sel.setPathEffect(new DashPathEffect(new float[]{12,8}, 0)); canvas.drawRect(r, sel);
    }

    private Path pathFor(InkModel.Element s) {
        Path path = new Path(); if (s.points.isEmpty()) return path;
        InkModel.Point first = s.points.get(0); path.moveTo(first.x, first.y);
        for (int i=1; i<s.points.size(); i++) { InkModel.Point prev = s.points.get(i-1); InkModel.Point p = s.points.get(i); path.quadTo(prev.x, prev.y, (prev.x + p.x)/2f, (prev.y + p.y)/2f); }
        InkModel.Point last = s.points.get(s.points.size()-1); path.lineTo(last.x, last.y); return path;
    }
    private float averagePressure(InkModel.Element s) { float sum = 0f; for (InkModel.Point p : s.points) sum += p.p; return sum / Math.max(1, s.points.size()); }
    private float toolWidth(InkModel.Element s, float pressure) {
        float base = s.width;
        if ("Ballpoint".equals(s.tool)) return base * (0.85f + pressure * 0.25f);
        if ("Fountain".equals(s.tool)) return base * (0.55f + pressure * 0.95f);
        if ("Calligraphy".equals(s.tool)) return base * 1.55f;
        if ("Brush".equals(s.tool)) return base * (0.35f + pressure * 1.6f);
        if ("Pencil".equals(s.tool)) return base * 0.85f;
        if ("Charcoal".equals(s.tool)) return base * 1.75f;
        if ("Marker".equals(s.tool)) return base * 1.65f;
        if ("Highlighter".equals(s.tool)) return base * 3.2f;
        if ("Neon".equals(s.tool)) return base * 1.45f;
        return base;
    }
    private float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
}
