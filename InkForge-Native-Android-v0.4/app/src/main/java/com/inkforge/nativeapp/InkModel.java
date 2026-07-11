package com.inkforge.nativeapp;

import android.graphics.RectF;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class InkModel {
    public static String id() { return UUID.randomUUID().toString(); }

    public static class Point {
        public float x, y, p;
        public long t;
        public Point(float x, float y, float p, long t) { this.x=x; this.y=y; this.p=p; this.t=t; }
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("x", x); o.put("y", y); o.put("p", p); o.put("t", t);
            return o;
        }
        public static Point fromJson(JSONObject o) {
            return new Point((float)o.optDouble("x"), (float)o.optDouble("y"),
                    (float)o.optDouble("p", 0.55), o.optLong("t", System.currentTimeMillis()));
        }
    }

    public static class Element {
        public String id = id();
        public String kind = "stroke"; // stroke, shape, text, sticky, image
        public String layerId = "base";
        public String tool = "Ballpoint";
        public String color = "#111111";
        public String fillColor = "#00000000";
        public float width = 4f;
        public float opacity = 1f;
        public String shapeType = "Line";
        public float x1, y1, x2, y2;
        public String text = "";
        public String mimeType = "";
        public String base64Data = "";
        public String groupId = "";
        public String audioClipId = "";
        public long audioStartMs = -1;
        public long audioEndMs = -1;
        public final ArrayList<Point> points = new ArrayList<>();
        public long createdAt = System.currentTimeMillis();
        public long updatedAt = System.currentTimeMillis();

        public Element() {}
        public Element(String kind) { this.kind = kind; }

        public RectF bounds() {
            if ("stroke".equals(kind)) {
                if (points.isEmpty()) return new RectF();
                float minX=points.get(0).x, minY=points.get(0).y, maxX=minX, maxY=minY;
                for (Point p: points) { minX=Math.min(minX,p.x); minY=Math.min(minY,p.y); maxX=Math.max(maxX,p.x); maxY=Math.max(maxY,p.y); }
                float pad = Math.max(12f, width * 3f);
                return new RectF(minX-pad, minY-pad, maxX+pad, maxY+pad);
            }
            float l=Math.min(x1,x2), r=Math.max(x1,x2), t=Math.min(y1,y2), b=Math.max(y1,y2);
            if (Math.abs(r-l) < 6) r = l + 6;
            if (Math.abs(b-t) < 6) b = t + 6;
            return new RectF(l, t, r, b);
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("kind", kind); o.put("layerId", layerId); o.put("tool", tool);
            o.put("color", color); o.put("fillColor", fillColor); o.put("width", width); o.put("opacity", opacity);
            o.put("shapeType", shapeType); o.put("x1", x1); o.put("y1", y1); o.put("x2", x2); o.put("y2", y2);
            o.put("text", text); o.put("mimeType", mimeType); o.put("base64Data", base64Data);
            o.put("groupId", groupId); o.put("audioClipId", audioClipId); o.put("audioStartMs", audioStartMs); o.put("audioEndMs", audioEndMs);
            o.put("createdAt", createdAt); o.put("updatedAt", updatedAt);
            JSONArray arr = new JSONArray();
            for (Point p: points) arr.put(p.toJson());
            o.put("points", arr);
            return o;
        }
        public static Element fromJson(JSONObject o) throws JSONException {
            Element e = new Element(o.optString("kind", "stroke"));
            e.id = o.optString("id", id()); e.layerId = o.optString("layerId", "base"); e.tool = o.optString("tool", "Ballpoint");
            e.color = o.optString("color", "#111111"); e.fillColor = o.optString("fillColor", "#00000000");
            e.width = (float)o.optDouble("width", 4); e.opacity = (float)o.optDouble("opacity", 1);
            e.shapeType = o.optString("shapeType", "Line"); e.x1=(float)o.optDouble("x1"); e.y1=(float)o.optDouble("y1"); e.x2=(float)o.optDouble("x2"); e.y2=(float)o.optDouble("y2");
            e.text = o.optString("text", ""); e.mimeType = o.optString("mimeType", ""); e.base64Data = o.optString("base64Data", "");
            e.groupId = o.optString("groupId", ""); e.audioClipId = o.optString("audioClipId", ""); e.audioStartMs = o.optLong("audioStartMs", -1); e.audioEndMs = o.optLong("audioEndMs", -1);
            e.createdAt = o.optLong("createdAt", System.currentTimeMillis()); e.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            JSONArray arr = o.optJSONArray("points");
            if (arr != null) for (int i=0; i<arr.length(); i++) e.points.add(Point.fromJson(arr.getJSONObject(i)));
            return e;
        }
    }

    public static class AudioClip {
        public String id = id();
        public String name = "Audio";
        public String uri = "";
        public long startedAt = System.currentTimeMillis();
        public long durationMs = 0;
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject(); o.put("id", id); o.put("name", name); o.put("uri", uri); o.put("startedAt", startedAt); o.put("durationMs", durationMs); return o;
        }
        public static AudioClip fromJson(JSONObject o) {
            AudioClip a = new AudioClip(); a.id=o.optString("id", id()); a.name=o.optString("name", "Audio"); a.uri=o.optString("uri", ""); a.startedAt=o.optLong("startedAt", System.currentTimeMillis()); a.durationMs=o.optLong("durationMs", 0); return a;
        }
    }

    public static class Layer {
        public String id = id();
        public String name = "Layer";
        public boolean visible = true;
        public boolean locked = false;
        public Layer() {}
        public Layer(String id, String name) { this.id=id; this.name=name; }
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject(); o.put("id", id); o.put("name", name); o.put("visible", visible); o.put("locked", locked); return o;
        }
        public static Layer fromJson(JSONObject o) {
            Layer l = new Layer(); l.id=o.optString("id", id()); l.name=o.optString("name", "Layer"); l.visible=o.optBoolean("visible", true); l.locked=o.optBoolean("locked", false); return l;
        }
    }

    public static class Page {
        public String id = id();
        public String notebookId = "default-notebook";
        public String name = "Page";
        public String template = "Ruled";
        public String backgroundColor = "#ffffff";
        public String lineColor = "#dce1e8";
        public boolean bookmarked = false;
        public final ArrayList<String> tags = new ArrayList<>();
        public String ocrText = "";
        public final ArrayList<AudioClip> audioClips = new ArrayList<>();
        public final ArrayList<Layer> layers = new ArrayList<>();
        public String activeLayerId = "base";
        public final ArrayList<Element> elements = new ArrayList<>();
        public long createdAt = System.currentTimeMillis();
        public long updatedAt = System.currentTimeMillis();
        public Page() { layers.add(new Layer("base", "Base")); }
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("notebookId", notebookId); o.put("name", name); o.put("template", template);
            o.put("backgroundColor", backgroundColor); o.put("lineColor", lineColor); o.put("bookmarked", bookmarked);
            o.put("activeLayerId", activeLayerId); o.put("ocrText", ocrText); o.put("createdAt", createdAt); o.put("updatedAt", updatedAt);
            JSONArray audioArr = new JSONArray(); for (AudioClip a: audioClips) audioArr.put(a.toJson()); o.put("audioClips", audioArr);
            JSONArray tagArr = new JSONArray(); for (String t: tags) tagArr.put(t); o.put("tags", tagArr);
            JSONArray layerArr = new JSONArray(); for (Layer l: layers) layerArr.put(l.toJson()); o.put("layers", layerArr);
            JSONArray arr = new JSONArray(); for (Element e : elements) arr.put(e.toJson()); o.put("elements", arr);
            return o;
        }
        public static Page fromJson(JSONObject o) throws JSONException {
            Page p = new Page(); p.layers.clear();
            p.id = o.optString("id", id()); p.notebookId=o.optString("notebookId", "default-notebook");
            p.name = o.optString("name", "Page"); p.template = o.optString("template", "Ruled");
            p.backgroundColor=o.optString("backgroundColor", "#ffffff"); p.lineColor=o.optString("lineColor", "#dce1e8");
            p.bookmarked=o.optBoolean("bookmarked", false); p.activeLayerId=o.optString("activeLayerId", "base");
            p.createdAt = o.optLong("createdAt", System.currentTimeMillis()); p.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
            p.ocrText = o.optString("ocrText", "");
            JSONArray audio = o.optJSONArray("audioClips"); if (audio != null) for (int i=0; i<audio.length(); i++) p.audioClips.add(AudioClip.fromJson(audio.getJSONObject(i)));
            JSONArray tags = o.optJSONArray("tags"); if (tags != null) for (int i=0; i<tags.length(); i++) p.tags.add(tags.optString(i));
            JSONArray layers = o.optJSONArray("layers"); if (layers != null) for (int i=0; i<layers.length(); i++) p.layers.add(Layer.fromJson(layers.getJSONObject(i)));
            if (p.layers.isEmpty()) p.layers.add(new Layer("base", "Base"));
            JSONArray arr = o.optJSONArray("elements");
            if (arr != null) for (int i=0; i<arr.length(); i++) p.elements.add(Element.fromJson(arr.getJSONObject(i)));
            // Backward compatibility with v0.1 strokes array
            JSONArray old = o.optJSONArray("strokes");
            if (old != null) for (int i=0; i<old.length(); i++) {
                Element e = Element.fromJson(old.getJSONObject(i)); e.kind = "stroke"; p.elements.add(e);
            }
            return p;
        }
    }

    public static class Notebook {
        public String id = id();
        public String folderId = "default-folder";
        public String name = "Notebook";
        public String color = "#2563eb";
        public String defaultTemplate = "Ruled";
        public final ArrayList<String> pageIds = new ArrayList<>();
        public long createdAt = System.currentTimeMillis();
        public long updatedAt = System.currentTimeMillis();
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject(); o.put("id", id); o.put("folderId", folderId); o.put("name", name); o.put("color", color); o.put("defaultTemplate", defaultTemplate); o.put("createdAt", createdAt); o.put("updatedAt", updatedAt);
            JSONArray arr = new JSONArray(); for (String id: pageIds) arr.put(id); o.put("pageIds", arr); return o;
        }
        public static Notebook fromJson(JSONObject o) {
            Notebook n = new Notebook(); n.id=o.optString("id", id()); n.folderId=o.optString("folderId", "default-folder"); n.name=o.optString("name", "Notebook"); n.color=o.optString("color", "#2563eb"); n.defaultTemplate=o.optString("defaultTemplate", "Ruled"); n.createdAt=o.optLong("createdAt", System.currentTimeMillis()); n.updatedAt=o.optLong("updatedAt", System.currentTimeMillis());
            JSONArray arr=o.optJSONArray("pageIds"); if (arr!=null) for(int i=0;i<arr.length();i++) n.pageIds.add(arr.optString(i)); return n;
        }
    }

    public static class Folder {
        public String id = id();
        public String name = "Folder";
        public final ArrayList<String> notebookIds = new ArrayList<>();
        public JSONObject toJson() throws JSONException { JSONObject o = new JSONObject(); o.put("id", id); o.put("name", name); JSONArray arr=new JSONArray(); for(String n:notebookIds) arr.put(n); o.put("notebookIds", arr); return o; }
        public static Folder fromJson(JSONObject o) { Folder f=new Folder(); f.id=o.optString("id", id()); f.name=o.optString("name", "Folder"); JSONArray arr=o.optJSONArray("notebookIds"); if(arr!=null) for(int i=0;i<arr.length();i++) f.notebookIds.add(arr.optString(i)); return f; }
    }

    public static class Workspace {
        public int version = 3;
        public String name = "InkForge Native Workspace";
        public String activeFolderId = "default-folder";
        public String activeNotebookId = "default-notebook";
        public String activePageId;
        public final ArrayList<Folder> folders = new ArrayList<>();
        public final ArrayList<Notebook> notebooks = new ArrayList<>();
        public final ArrayList<Page> pages = new ArrayList<>();
        public final ArrayList<Page> trash = new ArrayList<>();
        public long updatedAt = System.currentTimeMillis();
        public Workspace() {
            Folder f = new Folder(); f.id = "default-folder"; f.name = "My Notes";
            Notebook n = new Notebook(); n.id = "default-notebook"; n.folderId = f.id; n.name = "Main Notebook";
            Page p = new Page(); p.notebookId = n.id; p.name = "Page 1"; n.pageIds.add(p.id); f.notebookIds.add(n.id);
            folders.add(f); notebooks.add(n); pages.add(p); activePageId = p.id;
        }
        public Page activePage() {
            for (Page p : pages) if (p.id.equals(activePageId)) return p;
            Notebook n = activeNotebook();
            if (!n.pageIds.isEmpty()) activePageId = n.pageIds.get(0);
            for (Page p: pages) if (p.id.equals(activePageId)) return p;
            Page p = new Page(); p.notebookId = n.id; p.name = "Page " + (n.pageIds.size()+1); pages.add(p); n.pageIds.add(p.id); activePageId = p.id; return p;
        }
        public Notebook activeNotebook() {
            for (Notebook n: notebooks) if (n.id.equals(activeNotebookId)) return n;
            if (notebooks.isEmpty()) {
                Notebook n = new Notebook(); notebooks.add(n); activeNotebookId = n.id;
            }
            return notebooks.get(0);
        }
        public int activePageIndexInNotebook() {
            Notebook n = activeNotebook();
            for (int i=0;i<n.pageIds.size();i++) if (n.pageIds.get(i).equals(activePageId)) return i;
            return 0;
        }
        public Page pageById(String id) { for(Page p: pages) if(p.id.equals(id)) return p; return null; }
        public Notebook notebookById(String id) { for(Notebook n: notebooks) if(n.id.equals(id)) return n; return null; }
        public Folder folderById(String id) { for(Folder f: folders) if(f.id.equals(id)) return f; return null; }

        public Page newPage() {
            Notebook n = activeNotebook(); Page p = new Page(); p.notebookId=n.id; p.template=n.defaultTemplate; p.name="Page " + (n.pageIds.size()+1);
            pages.add(p); n.pageIds.add(p.id); activePageId=p.id; updatedAt=System.currentTimeMillis(); return p;
        }
        public Notebook newNotebook(String name) {
            Folder f = folderById(activeFolderId); if (f == null) { f = new Folder(); folders.add(f); activeFolderId=f.id; }
            Notebook n = new Notebook(); n.folderId=f.id; n.name=name == null || name.trim().isEmpty() ? "Notebook " + (notebooks.size()+1) : name.trim();
            Page p = new Page(); p.notebookId=n.id; p.name="Page 1"; n.pageIds.add(p.id); f.notebookIds.add(n.id); notebooks.add(n); pages.add(p); activeNotebookId=n.id; activePageId=p.id; updatedAt=System.currentTimeMillis(); return n;
        }
        public void deleteActivePageToTrash() {
            Notebook n = activeNotebook(); Page p = activePage(); if (n.pageIds.size() <= 1) return;
            pages.remove(p); trash.add(p); n.pageIds.remove(p.id);
            activePageId = n.pageIds.get(Math.max(0, Math.min(n.pageIds.size()-1, activePageIndexInNotebook())));
            updatedAt=System.currentTimeMillis();
        }
        public void restoreLastTrash() {
            if (trash.isEmpty()) return;
            Page p = trash.remove(trash.size()-1); Notebook n = activeNotebook(); p.notebookId=n.id; pages.add(p); n.pageIds.add(p.id); activePageId=p.id; updatedAt=System.currentTimeMillis();
        }
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("app", "InkForge Native Android"); o.put("version", version); o.put("name", name);
            o.put("activeFolderId", activeFolderId); o.put("activeNotebookId", activeNotebookId); o.put("activePageId", activePageId); o.put("updatedAt", System.currentTimeMillis());
            JSONArray farr=new JSONArray(); for(Folder f: folders) farr.put(f.toJson()); o.put("folders", farr);
            JSONArray narr=new JSONArray(); for(Notebook n: notebooks) narr.put(n.toJson()); o.put("notebooks", narr);
            JSONArray parr = new JSONArray(); for (Page p : pages) parr.put(p.toJson()); o.put("pages", parr);
            JSONArray tarr = new JSONArray(); for (Page p : trash) tarr.put(p.toJson()); o.put("trash", tarr);
            return o;
        }
        public static Workspace fromJson(String text) throws JSONException {
            JSONObject o = new JSONObject(text);
            Workspace w = new Workspace(); w.folders.clear(); w.notebooks.clear(); w.pages.clear(); w.trash.clear();
            w.version = o.optInt("version", 2); w.name = o.optString("name", "InkForge Native Workspace");
            JSONArray farr=o.optJSONArray("folders"); if(farr!=null) for(int i=0;i<farr.length();i++) w.folders.add(Folder.fromJson(farr.getJSONObject(i)));
            JSONArray narr=o.optJSONArray("notebooks"); if(narr!=null) for(int i=0;i<narr.length();i++) w.notebooks.add(Notebook.fromJson(narr.getJSONObject(i)));
            JSONArray parr=o.optJSONArray("pages"); if(parr!=null) for(int i=0;i<parr.length();i++) w.pages.add(Page.fromJson(parr.getJSONObject(i)));
            JSONArray tarr=o.optJSONArray("trash"); if(tarr!=null) for(int i=0;i<tarr.length();i++) w.trash.add(Page.fromJson(tarr.getJSONObject(i)));
            if (w.folders.isEmpty()) { Folder f=new Folder(); f.id="default-folder"; f.name="My Notes"; w.folders.add(f); }
            if (w.notebooks.isEmpty()) { Notebook n=new Notebook(); n.id="default-notebook"; n.folderId=w.folders.get(0).id; n.name="Main Notebook"; w.notebooks.add(n); w.folders.get(0).notebookIds.add(n.id); }
            if (w.pages.isEmpty()) { Page p=new Page(); p.notebookId=w.notebooks.get(0).id; w.pages.add(p); w.notebooks.get(0).pageIds.add(p.id); }
            // v0.1 compatibility: if no notebooks/folders, attach pages to default notebook
            if (w.notebooks.get(0).pageIds.isEmpty()) for(Page p: w.pages) { p.notebookId=w.notebooks.get(0).id; w.notebooks.get(0).pageIds.add(p.id); }
            w.activeFolderId=o.optString("activeFolderId", w.folders.get(0).id); w.activeNotebookId=o.optString("activeNotebookId", w.notebooks.get(0).id); w.activePageId=o.optString("activePageId", w.pages.get(0).id);
            w.updatedAt = o.optLong("updatedAt", System.currentTimeMillis()); return w;
        }
    }

    public static class PenPreset {
        public String name, tool, color;
        public float width, opacity;
        public PenPreset(String name, String tool, String color, float width, float opacity) { this.name=name; this.tool=tool; this.color=color; this.width=width; this.opacity=opacity; }
        JSONObject toJson() throws JSONException { JSONObject o=new JSONObject(); o.put("name", name); o.put("tool", tool); o.put("color", color); o.put("width", width); o.put("opacity", opacity); return o; }
        static PenPreset fromJson(JSONObject o) { return new PenPreset(o.optString("name", "Pen"), o.optString("tool", "Ballpoint"), o.optString("color", "#111111"), (float)o.optDouble("width", 4), (float)o.optDouble("opacity", 1)); }
        static JSONArray toJsonArray(List<PenPreset> presets) throws JSONException { JSONArray arr=new JSONArray(); for(PenPreset p: presets) arr.put(p.toJson()); return arr; }
    }
}
