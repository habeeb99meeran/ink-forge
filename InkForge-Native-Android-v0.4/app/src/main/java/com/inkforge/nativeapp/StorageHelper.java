package com.inkforge.nativeapp;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class StorageHelper {
    private static final String PREFS = "inkforge_storage";
    private static final String KEY_TREE = "tree_uri";
    private final Context context;
    private final ContentResolver resolver;
    private Uri treeUri;

    public StorageHelper(Context context) {
        this.context = context;
        this.resolver = context.getContentResolver();
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE, null);
        if (saved != null) treeUri = Uri.parse(saved);
    }

    public boolean isConnected() { return treeUri != null; }
    public Uri getTreeUri() { return treeUri; }

    public void setTreeUri(Uri uri) {
        treeUri = uri;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TREE, uri.toString()).apply();
    }

    public Uri rootDocumentUri() {
        if (treeUri == null) return null;
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri));
    }

    public void ensureStructure() throws Exception {
        Uri root = rootDocumentUri();
        if (root == null) throw new IllegalStateException("Storage folder not connected");
        Uri workspaces = getOrCreateDir(root, "workspaces");
        Uri def = getOrCreateDir(workspaces, "default");
        getOrCreateDir(def, "pages");
        getOrCreateDir(def, "notebooks");
        getOrCreateDir(def, "assets");
        getOrCreateDir(def, "images");
        getOrCreateDir(def, "audio");
        getOrCreateDir(def, "snapshots");
        getOrCreateDir(def, "trash");
        getOrCreateDir(def, "exports");
        getOrCreateDir(def, "logs");
        JSONObject manifest = new JSONObject();
        manifest.put("app", "InkForge Native Android");
        manifest.put("storageFormatVersion", 3);
        manifest.put("workspaceId", "default");
        manifest.put("lastOpenedAt", System.currentTimeMillis());
        writeText(getOrCreateFile(root, "application/json", "manifest.json"), manifest.toString(2));
    }

    public InkModel.Workspace loadWorkspace() throws Exception {
        if (treeUri == null) return new InkModel.Workspace();
        ensureStructure();
        Uri file = getOrCreateFile(workspaceDir(), "application/json", "workspace.json");
        String text = readText(file);
        if (text == null || text.trim().isEmpty()) return new InkModel.Workspace();
        return InkModel.Workspace.fromJson(text);
    }

    public void saveWorkspace(InkModel.Workspace workspace, boolean makeSnapshot) throws Exception {
        ensureStructure();
        String data = workspace.toJson().toString(2);
        atomicWriteText(workspaceDir(), "workspace.json", data);
        saveSeparatePageFiles(workspace);
        saveNotebookIndex(workspace);
        if (makeSnapshot) {
            Uri snapshots = getOrCreateDir(workspaceDir(), "snapshots");
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            writeText(getOrCreateFile(snapshots, "application/json", "workspace-" + stamp + ".json"), data);
        }
        updateManifest(workspace, data);
    }

    private void updateManifest(InkModel.Workspace workspace, String data) throws Exception {
        Uri root = rootDocumentUri();
        JSONObject manifest = new JSONObject();
        manifest.put("app", "InkForge Native Android");
        manifest.put("storageFormatVersion", 3);
        manifest.put("workspaceId", "default");
        manifest.put("workspaceName", workspace.name);
        manifest.put("folderCount", workspace.folders.size());
        manifest.put("notebookCount", workspace.notebooks.size());
        manifest.put("pageCount", workspace.pages.size());
        manifest.put("trashCount", workspace.trash.size());
        manifest.put("lastSuccessfulSaveAt", System.currentTimeMillis());
        manifest.put("workspaceSha256", sha256(data));
        writeText(getOrCreateFile(root, "application/json", "manifest.json"), manifest.toString(2));
    }

    private void saveSeparatePageFiles(InkModel.Workspace workspace) throws Exception {
        Uri pagesDir = getOrCreateDir(workspaceDir(), "pages");
        for (InkModel.Page p: workspace.pages) atomicWriteText(pagesDir, p.id + ".json", p.toJson().toString(2));
        Uri trashDir = getOrCreateDir(workspaceDir(), "trash");
        for (InkModel.Page p: workspace.trash) atomicWriteText(trashDir, p.id + ".json", p.toJson().toString(2));
    }

    private void saveNotebookIndex(InkModel.Workspace workspace) throws Exception {
        Uri notebooksDir = getOrCreateDir(workspaceDir(), "notebooks");
        for (InkModel.Notebook n: workspace.notebooks) atomicWriteText(notebooksDir, n.id + ".json", n.toJson().toString(2));
        JSONArray folders = new JSONArray(); for (InkModel.Folder f: workspace.folders) folders.put(f.toJson());
        atomicWriteText(workspaceDir(), "folders.json", folders.toString(2));
    }

    public Uri exportsDir() throws Exception { ensureStructure(); return getOrCreateDir(workspaceDir(), "exports"); }
    public Uri audioDir() throws Exception { ensureStructure(); return getOrCreateDir(workspaceDir(), "audio"); }
    public Uri createAudioFile(String fileName) throws Exception { return getOrCreateFile(audioDir(), "audio/mp4", fileName); }
    public Uri snapshotsDir() throws Exception { ensureStructure(); return getOrCreateDir(workspaceDir(), "snapshots"); }

    public void writeExport(String fileName, String mime, byte[] data) throws Exception {
        Uri file = getOrCreateFile(exportsDir(), mime, fileName);
        try (OutputStream out = resolver.openOutputStream(file, "wt")) {
            if (out == null) throw new IllegalStateException("Could not open export stream");
            out.write(data); out.flush();
        }
    }

    public byte[] readAllBytes(Uri uri) throws Exception {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return new byte[0];
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private Uri workspaceDir() throws Exception {
        Uri root = rootDocumentUri();
        Uri workspaces = getOrCreateDir(root, "workspaces");
        return getOrCreateDir(workspaces, "default");
    }

    public Uri getOrCreateDir(Uri parent, String name) throws Exception {
        Uri existing = findChild(parent, name);
        if (existing != null) return existing;
        Uri created = DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name);
        if (created == null) throw new IllegalStateException("Could not create folder: " + name);
        return created;
    }

    public Uri getOrCreateFile(Uri parent, String mime, String name) throws Exception {
        Uri existing = findChild(parent, name);
        if (existing != null) return existing;
        Uri created = DocumentsContract.createDocument(resolver, parent, mime, name);
        if (created == null) throw new IllegalStateException("Could not create file: " + name);
        return created;
    }

    public Uri findChild(Uri parent, String displayName) throws Exception {
        if (treeUri == null || parent == null) return null;
        String parentId = DocumentsContract.getDocumentId(parent);
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId);
        String[] projection = new String[] { DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME };
        try (Cursor cursor = resolver.query(childrenUri, projection, null, null, null)) {
            if (cursor == null) return null;
            while (cursor.moveToNext()) {
                String docId = cursor.getString(0); String name = cursor.getString(1);
                if (displayName.equals(name)) return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
            }
        }
        return null;
    }

    public void atomicWriteText(Uri parent, String name, String text) throws Exception {
        String tmp = name + ".tmp";
        Uri tmpFile = getOrCreateFile(parent, "application/json", tmp);
        writeText(tmpFile, text);
        String check = readText(tmpFile);
        if (check == null || !check.trim().equals(text.trim())) throw new IllegalStateException("Verification failed for " + name);
        Uri current = getOrCreateFile(parent, "application/json", name);
        writeText(current, text);
        try { DocumentsContract.deleteDocument(resolver, tmpFile); } catch(Exception ignored) {}
    }

    public void writeText(Uri uri, String text) throws Exception {
        try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
            if (out == null) throw new IllegalStateException("Could not open output stream");
            out.write(text.getBytes(StandardCharsets.UTF_8)); out.flush();
        }
    }

    public String readText(Uri uri) throws Exception {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) return "";
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        }
    }

    private String sha256(String data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(); for(byte b: digest) sb.append(String.format(Locale.US, "%02x", b)); return sb.toString();
    }
}
