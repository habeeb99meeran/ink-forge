package com.inkforge.nativeapp;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Handler;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_OPEN_TREE = 44;
    private static final int REQ_OPEN_IMAGE = 45;
    private static final int REQ_OPEN_PDF = 46;
    private DrawingView drawingView;
    private TextView statusText, pageText, zoomText, toolbarTitle;
    private EditText colorInput, fillColorInput;
    private SeekBar sizeSeek, opacitySeek;
    private Spinner toolSpinner, templateSpinner, layerSpinner;
    private LinearLayout favBar, toolbarPanel, sidebarPanel, inspectorPanel;
    private Button toolbarToggle, lockBtn, audioBtn;
    private StorageHelper storage;
    private InkModel.Workspace workspace;
    private final Handler saveHandler = new Handler();
    private boolean savePending = false;
    private boolean viewLocked = false;
    private boolean toolbarCollapsed = true;
    private MediaRecorder recorder;
    private ParcelFileDescriptor audioPfd;
    private boolean recording = false;
    private InkModel.AudioClip activeAudioClip;
    private final ArrayList<InkModel.PenPreset> favorites = new ArrayList<>();

    private final String[] tools = new String[]{"Ballpoint","Fountain","Calligraphy","Brush","Pencil","Charcoal","Marker","Highlighter","Neon","Dashed","Dotted","Eraser","Select","Lasso","Line","Arrow","Rectangle","Ellipse","Circle","Compass","Triangle","Diamond","Flowchart","Connector","Text","Sticky"};
    private final String[] templates = new String[]{"Ruled","Plain","Grid","Dotted","Three-line","Cornell","Planner","Music"};

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        storage = new StorageHelper(this);
        toolbarCollapsed = getPreferences(MODE_PRIVATE).getBoolean("toolbarCollapsed", true);
        loadFavorites();
        workspace = new InkModel.Workspace();
        buildUi();
        tryLoadWorkspace();
        drawingView.setPage(workspace.activePage());
        refreshAllUi();
        updateStorageStatus("Ready");
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 80);
        if (!storage.isConnected()) showFirstRunStorageDialog();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(233, 237, 243));

        LinearLayout appShell = new LinearLayout(this);
        appShell.setOrientation(LinearLayout.VERTICAL);
        appShell.setBackgroundColor(Color.rgb(233, 237, 243));
        root.addView(appShell, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout topbar = new LinearLayout(this);
        topbar.setOrientation(LinearLayout.HORIZONTAL);
        topbar.setGravity(Gravity.CENTER_VERTICAL);
        topbar.setPadding(dp(10), 0, dp(10), 0);
        topbar.setBackgroundColor(Color.WHITE);
        appShell.addView(topbar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));

        LinearLayout brandBox = new LinearLayout(this);
        brandBox.setOrientation(LinearLayout.HORIZONTAL);
        brandBox.setGravity(Gravity.CENTER_VERTICAL);
        brandBox.setPadding(0, 0, dp(8), 0);
        TextView brandMark = label("✒");
        brandMark.setTextSize(15f);
        brandMark.setGravity(Gravity.CENTER);
        brandMark.setTextColor(Color.rgb(251, 191, 36));
        brandMark.setBackground(roundedBg(Color.rgb(17, 24, 39), Color.rgb(17, 24, 39), 8));
        brandBox.addView(brandMark, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView brand = label("InkForge");
        brand.setTextSize(18f);
        brand.setTextColor(Color.rgb(23, 32, 51));
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brandBox.addView(brand, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
        topbar.addView(brandBox, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));

        Button sidebarToggle = smallButton("Library");
        sidebarToggle.setOnClickListener(v -> {
            if (sidebarPanel != null) sidebarPanel.setVisibility(sidebarPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            drawingView.postDelayed(() -> { drawingView.fitPage(); updateZoom(); }, 90);
        });
        toolbarToggle = smallButton(toolbarCollapsed ? "Tools ▾" : "Tools ▴");
        toolbarToggle.setOnClickListener(v -> toggleToolbar());
        Button inspectorToggle = smallButton("Inspector");
        inspectorToggle.setOnClickListener(v -> {
            if (inspectorPanel != null) inspectorPanel.setVisibility(inspectorPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            drawingView.postDelayed(() -> { drawingView.fitPage(); updateZoom(); }, 90);
        });
        Button undoBtn = smallButton("Undo"); undoBtn.setOnClickListener(v -> drawingView.undo());
        Button saveBtn = smallButton("Save"); saveBtn.setOnClickListener(v -> saveNow(true));
        Button exportBtn = smallButton("Export"); exportBtn.setOnClickListener(v -> showExportDialog());
        topbar.addView(sidebarToggle); topbar.addView(toolbarToggle); topbar.addView(inspectorToggle); topbar.addView(undoBtn); topbar.addView(saveBtn); topbar.addView(exportBtn);

        pageText = label("Page");
        pageText.setTextSize(15f);
        pageText.setTextColor(Color.rgb(23, 32, 51));
        topbar.addView(pageText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button topZoomOut = smallButton("−"); topZoomOut.setOnClickListener(v -> { drawingView.zoomOut(); updateZoom(); });
        zoomText = label("100%");
        Button topZoomIn = smallButton("+"); topZoomIn.setOnClickListener(v -> { drawingView.zoomIn(); updateZoom(); });
        Button fitBtnTop = smallButton("Fit"); fitBtnTop.setOnClickListener(v -> { drawingView.fitPage(); updateZoom(); });
        lockBtn = smallButton("Lock"); lockBtn.setOnClickListener(v -> { viewLocked = !viewLocked; drawingView.setViewLocked(viewLocked); lockBtn.setText(viewLocked ? "Unlock" : "Lock"); });
        statusText = label("Ready");
        statusText.setTextSize(12f);
        statusText.setTextColor(Color.rgb(107, 116, 133));
        topbar.addView(topZoomOut); topbar.addView(zoomText); topbar.addView(topZoomIn); topbar.addView(fitBtnTop); topbar.addView(lockBtn); topbar.addView(statusText);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        appShell.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        sidebarPanel = new LinearLayout(this);
        sidebarPanel.setOrientation(LinearLayout.VERTICAL);
        sidebarPanel.setPadding(dp(10), dp(10), dp(10), dp(10));
        sidebarPanel.setBackgroundColor(Color.WHITE);
        sidebarPanel.setClipToOutline(false);
        FrameLayout.LayoutParams sidebarLp = new FrameLayout.LayoutParams(dp(292), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.TOP);
        sidebarLp.topMargin = dp(56);
        root.addView(sidebarPanel, sidebarLp);
        sidebarPanel.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 21) sidebarPanel.setElevation(dp(18));

        LinearLayout sideHead = new LinearLayout(this);
        sideHead.setOrientation(LinearLayout.HORIZONTAL);
        sideHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView libTitle = label("Library");
        libTitle.setTextSize(16f);
        libTitle.setTextColor(Color.rgb(23, 32, 51));
        Button openLib = smallButton("Open"); openLib.setOnClickListener(v -> showLibraryDialog());
        sideHead.addView(libTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        sideHead.addView(openLib);
        sidebarPanel.addView(sideHead);

        Button newNotebookBtn = smallButton("+ Notebook"); newNotebookBtn.setOnClickListener(v -> showNewNotebookDialog());
        Button newPageBtn = smallButton("+ Page"); newPageBtn.setOnClickListener(v -> newPage());
        Button prevBtn = smallButton("◀ Previous page"); prevBtn.setOnClickListener(v -> gotoPage(-1));
        Button nextBtn = smallButton("Next page ▶"); nextBtn.setOnClickListener(v -> gotoPage(1));
        sidebarPanel.addView(newNotebookBtn); sidebarPanel.addView(newPageBtn); sidebarPanel.addView(prevBtn); sidebarPanel.addView(nextBtn);

        TextView libraryHint = label("Use Open for the full notebook/page tree. This panel stays close to the web app layout and can be hidden from the top bar.");
        libraryHint.setTextColor(Color.rgb(107, 116, 133));
        libraryHint.setPadding(0, dp(12), 0, dp(6));
        sidebarPanel.addView(libraryHint);

        Button trashBtn = smallButton("Trash current page"); trashBtn.setOnClickListener(v -> confirmDeletePage());
        Button restoreBtn = smallButton("Restore latest trash"); restoreBtn.setOnClickListener(v -> { workspace.restoreLastTrash(); drawingView.setPage(workspace.activePage()); refreshAllUi(); saveNow(false); });
        sidebarPanel.addView(trashBtn); sidebarPanel.addView(restoreBtn);

        FrameLayout mainArea = new FrameLayout(this);
        mainArea.setBackgroundColor(Color.rgb(219, 225, 233));
        body.addView(mainArea, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));

        drawingView = new DrawingView(this);
        drawingView.setListener(() -> scheduleSave());
        drawingView.setTextRequestListener((x, y, sticky) -> showTextDialog(x, y, sticky));
        mainArea.addView(drawingView, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        toolbarPanel = new LinearLayout(this);
        toolbarPanel.setOrientation(LinearLayout.VERTICAL);
        toolbarPanel.setPadding(dp(8), dp(7), dp(8), dp(8));
        toolbarPanel.setBackground(roundedBg(Color.argb(246, 255, 255, 255), Color.rgb(217, 224, 233), 14));
        toolbarPanel.setVisibility(toolbarCollapsed ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        dockLp.topMargin = dp(10);
        mainArea.addView(toolbarPanel, dockLp);

        toolbarTitle = label("Tools");
        toolbarTitle.setTextColor(Color.rgb(37, 99, 235));
        toolbarTitle.setTextSize(13f);
        toolbarPanel.addView(toolbarTitle);

        HorizontalScrollView toolScroll = new HorizontalScrollView(this);
        LinearLayout toolRow = new LinearLayout(this); toolRow.setGravity(Gravity.CENTER_VERTICAL); toolRow.setOrientation(LinearLayout.HORIZONTAL);
        Button penBtn = smallButton("Pen info"); penBtn.setOnClickListener(v -> showPenInfo());
        Button eraserQuick = smallButton("Eraser"); eraserQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Eraser")) toolSpinner.setSelection(i); });
        Button lassoQuick = smallButton("Lasso"); lassoQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Lasso")) toolSpinner.setSelection(i); });
        Button lineQuick = smallButton("Line"); lineQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Line")) toolSpinner.setSelection(i); });
        Button rectQuick = smallButton("Rect"); rectQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Rectangle")) toolSpinner.setSelection(i); });
        Button textQuick = smallButton("Text"); textQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Text")) toolSpinner.setSelection(i); });
        Button stickyQuick = smallButton("Sticky"); stickyQuick.setOnClickListener(v -> { for (int i=0;i<tools.length;i++) if (tools[i].equals("Sticky")) toolSpinner.setSelection(i); });
        Button imageBtn = smallButton("Image"); imageBtn.setOnClickListener(v -> chooseImage());
        Button pdfBtn = smallButton("PDF"); pdfBtn.setOnClickListener(v -> choosePdf());
        Button ocrBtn = smallButton("OCR"); ocrBtn.setOnClickListener(v -> runOcrOnPage());
        audioBtn = smallButton("Audio"); audioBtn.setOnClickListener(v -> showAudioDialog());
        Button geoBtn = smallButton("Geometry"); geoBtn.setOnClickListener(v -> showGeometryDialog());
        Button clearBtn = smallButton("Clear"); clearBtn.setOnClickListener(v -> confirmClear());
        Button fullBtn = smallButton("Full screen"); fullBtn.setOnClickListener(v -> hideSystemBars());
        toolRow.addView(penBtn); toolRow.addView(eraserQuick); toolRow.addView(lassoQuick); toolRow.addView(lineQuick); toolRow.addView(rectQuick); toolRow.addView(textQuick); toolRow.addView(stickyQuick); toolRow.addView(imageBtn); toolRow.addView(pdfBtn); toolRow.addView(ocrBtn); toolRow.addView(audioBtn); toolRow.addView(geoBtn); toolRow.addView(clearBtn); toolRow.addView(fullBtn);
        toolScroll.addView(toolRow); toolbarPanel.addView(toolScroll, new LinearLayout.LayoutParams(dp(760), LinearLayout.LayoutParams.WRAP_CONTENT));

        favBar = new LinearLayout(this);
        favBar.setOrientation(LinearLayout.VERTICAL);
        favBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        favBar.setBackground(roundedBg(Color.argb(246, 255, 255, 255), Color.rgb(203, 213, 225), 18));
        FrameLayout.LayoutParams favLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        favLp.leftMargin = dp(10);
        mainArea.addView(favBar, favLp);

        LinearLayout zoomRail = new LinearLayout(this);
        zoomRail.setOrientation(LinearLayout.VERTICAL);
        zoomRail.setGravity(Gravity.CENTER);
        zoomRail.setPadding(dp(5), dp(5), dp(5), dp(5));
        zoomRail.setBackground(roundedBg(Color.argb(246, 255, 255, 255), Color.rgb(203, 213, 225), 18));
        Button zOut = smallButton("−"); zOut.setOnClickListener(v -> { drawingView.zoomOut(); updateZoom(); });
        Button zIn = smallButton("+"); zIn.setOnClickListener(v -> { drawingView.zoomIn(); updateZoom(); });
        Button zFit = smallButton("Fit"); zFit.setOnClickListener(v -> { drawingView.fitPage(); updateZoom(); });
        zoomRail.addView(zIn); zoomRail.addView(zOut); zoomRail.addView(zFit);
        FrameLayout.LayoutParams zoomLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        zoomLp.rightMargin = dp(12);
        mainArea.addView(zoomRail, zoomLp);

        inspectorPanel = new LinearLayout(this);
        inspectorPanel.setOrientation(LinearLayout.VERTICAL);
        inspectorPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        inspectorPanel.setBackgroundColor(Color.WHITE);
        inspectorPanel.setClipToOutline(false);
        FrameLayout.LayoutParams inspectorLp = new FrameLayout.LayoutParams(dp(330), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.RIGHT | Gravity.TOP);
        inspectorLp.topMargin = dp(56);
        root.addView(inspectorPanel, inspectorLp);
        inspectorPanel.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 21) inspectorPanel.setElevation(dp(18));

        TextView inspectorTitle = label("Inspector");
        inspectorTitle.setTextSize(16f);
        inspectorTitle.setTextColor(Color.rgb(23, 32, 51));
        inspectorPanel.addView(inspectorTitle);

        toolSpinner = new Spinner(this);
        toolSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, tools));
        toolSpinner.setSelection(0);
        toolSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) { applyCurrentPenToView(); }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        inspectorPanel.addView(label("Tool")); inspectorPanel.addView(toolSpinner);

        colorInput = hexInput("#111111");
        fillColorInput = hexInput("#00000000");
        colorInput.setOnEditorActionListener((v, actionId, event) -> { applyCurrentPenToView(); return false; });
        fillColorInput.setOnEditorActionListener((v, actionId, event) -> { applyCurrentPenToView(); return false; });
        inspectorPanel.addView(label("Ink colour code")); inspectorPanel.addView(colorInput);
        inspectorPanel.addView(label("Fill colour code")); inspectorPanel.addView(fillColorInput);

        sizeSeek = new SeekBar(this); sizeSeek.setMax(80); sizeSeek.setProgress(4); sizeSeek.setOnSeekBarChangeListener(simpleSeek(() -> applyCurrentPenToView()));
        opacitySeek = new SeekBar(this); opacitySeek.setMax(100); opacitySeek.setProgress(100); opacitySeek.setOnSeekBarChangeListener(simpleSeek(() -> applyCurrentPenToView()));
        inspectorPanel.addView(label("Size")); inspectorPanel.addView(sizeSeek);
        inspectorPanel.addView(label("Opacity")); inspectorPanel.addView(opacitySeek);
        Button favAdd = smallButton("Save current pen to favourites"); favAdd.setOnClickListener(v -> addFavorite());
        inspectorPanel.addView(favAdd);

        templateSpinner = new Spinner(this);
        templateSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, templates));
        templateSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (workspace != null) { workspace.activePage().template = templates[position]; drawingView.invalidate(); scheduleSave(); }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        inspectorPanel.addView(label("Page template")); inspectorPanel.addView(templateSpinner);

        layerSpinner = new Spinner(this);
        layerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { if (workspace != null) setActiveLayerFromSpinner(position); }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        Button layerBtn = smallButton("Manage layers"); layerBtn.setOnClickListener(v -> showLayersDialog());
        inspectorPanel.addView(label("Layer")); inspectorPanel.addView(layerSpinner); inspectorPanel.addView(layerBtn);

        Button storageBtn = smallButton("Choose / reconnect storage folder"); storageBtn.setOnClickListener(v -> chooseStorageFolder());
        inspectorPanel.addView(storageBtn);

        setContentView(root);
        renderFavorites();
        applyCurrentPenToView();
        drawingView.postDelayed(() -> { drawingView.fitPage(); updateZoom(); }, 120);
    }

    private Button smallButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12f);
        b.setTextColor(Color.rgb(23, 32, 51));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setBackground(roundedBg(Color.rgb(245, 247, 250), Color.rgb(217, 224, 233), 9));
        if (Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
            b.setElevation(0);
        }
        return b;
    }
    private GradientDrawable roundedBg(int color, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), stroke);
        return d;
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private TextView label(String text) { TextView t = new TextView(this); t.setText(text); t.setTextSize(13f); t.setTextColor(Color.rgb(107, 116, 133)); t.setPadding(dp(8), dp(3), dp(8), dp(3)); return t; }
    private EditText hexInput(String text) { EditText e = new EditText(this); e.setSingleLine(true); e.setText(text); e.setTextSize(14f); e.setInputType(InputType.TYPE_CLASS_TEXT); e.setSelectAllOnFocus(true); e.setTextColor(Color.rgb(23,32,51)); e.setHintTextColor(Color.rgb(107,116,133)); return e; }
    private SeekBar.OnSeekBarChangeListener simpleSeek(Runnable r) { return new SeekBar.OnSeekBarChangeListener() { @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { r.run(); } @Override public void onStartTrackingTouch(SeekBar seekBar) {} @Override public void onStopTrackingTouch(SeekBar seekBar) {} }; }

    private void toggleToolbar() {
        toolbarCollapsed = !toolbarCollapsed;
        toolbarPanel.setVisibility(toolbarCollapsed ? View.GONE : View.VISIBLE);
        toolbarToggle.setText(toolbarCollapsed ? "Tools ▾" : "Tools ▴");
        getPreferences(MODE_PRIVATE).edit().putBoolean("toolbarCollapsed", toolbarCollapsed).apply();
        drawingView.postDelayed(() -> { drawingView.fitPage(); updateZoom(); }, 80);
    }

    private void showFirstRunStorageDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Choose InkForge folder")
                .setMessage("This native version saves notes as real device files. Create or select a folder such as Documents/InkForge. The app will save manifest.json, workspace.json, page JSON files, exports, snapshots, and trash there.")
                .setPositiveButton("Choose Folder", (d,w) -> chooseStorageFolder())
                .setNegativeButton("Later", null)
                .show();
    }

    private void chooseStorageFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(intent, REQ_OPEN_TREE);
    }
    private void chooseImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQ_OPEN_IMAGE);
    }
    private void choosePdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQ_OPEN_PDF);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN_TREE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData(); if (uri == null) return;
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(uri, flags);
            storage.setTreeUri(uri);
            try { storage.ensureStructure(); saveNow(true); updateStorageStatus("Storage connected"); Toast.makeText(this, "InkForge folder connected", Toast.LENGTH_LONG).show(); } catch (Exception e) { showError("Storage error", e); }
        } else if (requestCode == REQ_OPEN_IMAGE && resultCode == RESULT_OK && data != null) {
            try {
                Uri uri = data.getData(); if (uri == null) return;
                byte[] bytes = storage.readAllBytes(uri);
                String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                drawingView.addImageElement(b64, getContentResolver().getType(uri));
                scheduleSave();
            } catch(Exception e) { showError("Image import failed", e); }
        } else if (requestCode == REQ_OPEN_PDF && resultCode == RESULT_OK && data != null) {
            try { Uri uri = data.getData(); if (uri == null) return; importPdfAsNotebook(uri); } catch(Exception e) { showError("PDF import failed", e); }
        }
    }

    private void tryLoadWorkspace() {
        try {
            if (storage.isConnected()) workspace = storage.loadWorkspace();
            else workspace = new InkModel.Workspace();
        } catch (Exception e) { workspace = new InkModel.Workspace(); showError("Could not load workspace", e); }
    }

    private void refreshAllUi() {
        updatePageLabel(); updateZoom(); updateTemplateSelection(); updateLayerSpinner(); applyCurrentPenToView();
    }
    private void updatePageLabel() {
        InkModel.Notebook n = workspace.activeNotebook();
        int idx = workspace.activePageIndexInNotebook() + 1;
        pageText.setText(n.name + " · " + idx + "/" + Math.max(1, n.pageIds.size()) + (workspace.activePage().bookmarked ? " ★" : ""));
    }
    private void updateZoom() { if (zoomText != null && drawingView != null) zoomText.setText(String.format(Locale.US, "%.0f%%", drawingView.getZoomPercent())); }
    private void updateStorageStatus(String s) { if (statusText != null) statusText.setText(storage.isConnected() ? s : "No folder"); }
    private void updateTemplateSelection() { if (templateSpinner == null) return; String t = workspace.activePage().template; for (int i=0;i<templates.length;i++) if(templates[i].equals(t)) { templateSpinner.setSelection(i); break; } }
    private void updateLayerSpinner() {
        if (layerSpinner == null) return;
        ArrayList<String> names = new ArrayList<>();
        for (InkModel.Layer l: workspace.activePage().layers) names.add((l.visible?"":"🙈 ") + (l.locked?"🔒 ":"") + l.name);
        layerSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        int pos = 0; for (int i=0;i<workspace.activePage().layers.size();i++) if(workspace.activePage().layers.get(i).id.equals(workspace.activePage().activeLayerId)) pos=i;
        layerSpinner.setSelection(pos); drawingView.setActiveLayer(workspace.activePage().activeLayerId);
    }
    private void setActiveLayerFromSpinner(int position) {
        InkModel.Page p = workspace.activePage(); if (position >= 0 && position < p.layers.size()) { p.activeLayerId = p.layers.get(position).id; drawingView.setActiveLayer(p.activeLayerId); scheduleSave(); }
    }

    private void scheduleSave() {
        updateStorageStatus("Saving...");
        if (savePending) saveHandler.removeCallbacksAndMessages(null);
        savePending = true;
        saveHandler.postDelayed(() -> saveNow(false), 900);
    }
    private void saveNow(boolean snapshot) {
        savePending = false;
        if (!storage.isConnected()) { updateStorageStatus("Saved in memory only"); return; }
        try { storage.saveWorkspace(workspace, snapshot); updateStorageStatus(snapshot ? "Snapshot saved" : "Saved to device"); } catch (Exception e) { updateStorageStatus("Save error"); showError("Save failed", e); }
    }

    private void applyCurrentPenToView() {
        if (drawingView == null || toolSpinner == null || colorInput == null || sizeSeek == null) return;
        String tool = tools[toolSpinner.getSelectedItemPosition()];
        String col = normalizeHex(colorInput.getText().toString(), "#111111"); colorInput.setText(col); colorInput.setSelection(colorInput.length());
        String fill = normalizeHex(fillColorInput.getText().toString(), "#00000000"); fillColorInput.setText(fill); fillColorInput.setSelection(fillColorInput.length());
        float size = Math.max(1, sizeSeek.getProgress());
        float op = Math.max(5, opacitySeek.getProgress()) / 100f;
        drawingView.setTool(tool); drawingView.setPen(col, size, op); drawingView.setFillColor(fill);
    }
    private String normalizeHex(String raw, String fallback) {
        if (raw == null) return fallback;
        String s = raw.trim(); if (!s.startsWith("#")) s = "#" + s;
        if (s.matches("#[0-9a-fA-F]{6}") || s.matches("#[0-9a-fA-F]{8}")) return s.toLowerCase(Locale.US);
        return fallback;
    }

    private void addFavorite() {
        String tool = tools[toolSpinner.getSelectedItemPosition()];
        String col = normalizeHex(colorInput.getText().toString(), "#111111");
        float size = Math.max(1, sizeSeek.getProgress());
        float op = Math.max(5, opacitySeek.getProgress()) / 100f;
        favorites.add(new InkModel.PenPreset(tool + " " + (int)size, tool, col, size, op));
        saveFavorites(); renderFavorites(); Toast.makeText(this, "Favourite saved", Toast.LENGTH_SHORT).show();
    }
    private void renderFavorites() {
        if (favBar == null) return;
        favBar.removeAllViews();
        if (favorites.isEmpty()) {
            favorites.add(new InkModel.PenPreset("Blue Pen", "Ballpoint", "#1d4ed8", 4, 1));
            favorites.add(new InkModel.PenPreset("Pencil", "Pencil", "#4b5563", 5, .65f));
            favorites.add(new InkModel.PenPreset("Yellow", "Highlighter", "#facc15", 8, .28f));
            favorites.add(new InkModel.PenPreset("Red Mark", "Marker", "#dc2626", 6, .75f));
        }
        for (InkModel.PenPreset p: favorites) {
            Button b = smallButton(p.name);
            try { b.setTextColor(Color.parseColor(p.color)); } catch(Exception ignored) {}
            b.setOnClickListener(v -> applyFavorite(p)); favBar.addView(b);
        }
    }
    private void applyFavorite(InkModel.PenPreset p) {
        for (int i=0;i<tools.length;i++) if (tools[i].equals(p.tool)) { toolSpinner.setSelection(i); break; }
        colorInput.setText(p.color); sizeSeek.setProgress((int)p.width); opacitySeek.setProgress((int)(p.opacity * 100)); applyCurrentPenToView();
    }
    private void loadFavorites() {
        try {
            SharedPreferences sp = getSharedPreferences("inkforge_favorites", MODE_PRIVATE);
            String json = sp.getString("items", "[]"); JSONArray arr = new JSONArray(json);
            for (int i=0;i<arr.length();i++) favorites.add(InkModel.PenPreset.fromJson(arr.getJSONObject(i)));
        } catch(Exception ignored) {}
    }
    private void saveFavorites() {
        try { getSharedPreferences("inkforge_favorites", MODE_PRIVATE).edit().putString("items", InkModel.PenPreset.toJsonArray(favorites).toString()).apply(); } catch(Exception ignored) {}
    }

    private void gotoPage(int delta) {
        saveNow(false);
        InkModel.Notebook n = workspace.activeNotebook(); if (n.pageIds.isEmpty()) return;
        int idx = workspace.activePageIndexInNotebook(); idx = Math.max(0, Math.min(n.pageIds.size()-1, idx + delta)); workspace.activePageId = n.pageIds.get(idx);
        drawingView.setPage(workspace.activePage()); refreshAllUi();
    }
    private void newPage() { saveNow(false); workspace.newPage(); drawingView.setPage(workspace.activePage()); refreshAllUi(); scheduleSave(); }
    private void confirmDeletePage() {
        if (workspace.activeNotebook().pageIds.size() <= 1) { Toast.makeText(this, "A notebook must keep at least one page", Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this).setTitle("Move page to trash?").setMessage("The page can be restored using Restore.").setPositiveButton("Trash", (d,w)->{ workspace.deleteActivePageToTrash(); drawingView.setPage(workspace.activePage()); refreshAllUi(); saveNow(false); }).setNegativeButton("Cancel", null).show();
    }
    private void confirmClear() { new AlertDialog.Builder(this).setTitle("Clear current page?").setMessage("This removes all objects from the current page.").setPositiveButton("Clear", (d,w)->drawingView.clearPage()).setNegativeButton("Cancel", null).show(); }

    private void showNewNotebookDialog() {
        EditText input = new EditText(this); input.setHint("Notebook name");
        new AlertDialog.Builder(this).setTitle("New notebook").setView(input).setPositiveButton("Create", (d,w)->{ workspace.newNotebook(input.getText().toString()); drawingView.setPage(workspace.activePage()); refreshAllUi(); saveNow(true); }).setNegativeButton("Cancel", null).show();
    }
    private void showTextDialog(float x, float y, boolean sticky) {
        EditText input = new EditText(this); input.setMinLines(3); input.setHint(sticky ? "Sticky note text" : "Text");
        new AlertDialog.Builder(this).setTitle(sticky ? "Add sticky note" : "Add text").setView(input).setPositiveButton("Add", (d,w)-> drawingView.addTextElement(x, y, input.getText().toString(), sticky)).setNegativeButton("Cancel", null).show();
    }

    private void showLibraryDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(18,18,18,18); scroll.addView(list);
        list.addView(label("Notebooks"));
        for (InkModel.Notebook n: workspace.notebooks) {
            Button nb = smallButton((n.id.equals(workspace.activeNotebookId)?"✓ ":"") + n.name + " (" + n.pageIds.size() + " pages)");
            nb.setOnClickListener(v -> { workspace.activeNotebookId = n.id; if(!n.pageIds.isEmpty()) workspace.activePageId = n.pageIds.get(0); drawingView.setPage(workspace.activePage()); refreshAllUi(); });
            list.addView(nb);
            for (String pid: n.pageIds) {
                InkModel.Page p = workspace.pageById(pid); if (p == null) continue;
                Button pg = smallButton("   " + (p.id.equals(workspace.activePageId)?"✓ ":"") + p.name + (p.bookmarked?" ★":""));
                pg.setOnClickListener(v -> { workspace.activeNotebookId = n.id; workspace.activePageId = p.id; drawingView.setPage(workspace.activePage()); refreshAllUi(); });
                list.addView(pg);
            }
        }
        list.addView(label("Trash pages: " + workspace.trash.size()));
        new AlertDialog.Builder(this).setTitle("Library").setView(scroll).setPositiveButton("Close", null).setNeutralButton("New Notebook", (d,w)->showNewNotebookDialog()).show();
    }

    private void showLayersDialog() {
        InkModel.Page p = workspace.activePage();
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(18,18,18,18);
        for (InkModel.Layer l: p.layers) {
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox vis = new CheckBox(this); vis.setText(l.name); vis.setChecked(l.visible); vis.setOnCheckedChangeListener((buttonView, isChecked) -> { l.visible = isChecked; drawingView.setPage(p); scheduleSave(); });
            CheckBox lock = new CheckBox(this); lock.setText("Lock"); lock.setChecked(l.locked); lock.setOnCheckedChangeListener((buttonView, isChecked) -> { l.locked = isChecked; scheduleSave(); });
            row.addView(vis, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1)); row.addView(lock); box.addView(row);
        }
        Button add = smallButton("Add layer"); add.setOnClickListener(v -> { InkModel.Layer l = new InkModel.Layer(InkModel.id(), "Layer " + (p.layers.size()+1)); p.layers.add(l); p.activeLayerId = l.id; updateLayerSpinner(); drawingView.setActiveLayer(l.id); scheduleSave(); }); box.addView(add);
        new AlertDialog.Builder(this).setTitle("Layers").setView(box).setPositiveButton("Close", (d,w)->{ updateLayerSpinner(); drawingView.setPage(p); }).show();
    }

    private void showExportDialog() {
        final String[] items = {"Export current page as PNG", "Export current page as PDF", "Export all pages as PDF", "Export full workspace snapshot"};
        new AlertDialog.Builder(this).setTitle("Export").setItems(items, (d, which) -> {
            if (which == 0) exportPng(); else if (which == 1) exportPdf(false); else if (which == 2) exportPdf(true); else saveNow(true);
        }).show();
    }
    private void exportPng() {
        if (!storage.isConnected()) { Toast.makeText(this, "Choose storage folder first", Toast.LENGTH_SHORT).show(); return; }
        try {
            Bitmap bmp = drawingView.renderPageBitmap(); ByteArrayOutputStream out = new ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            String name = safeFileName(workspace.activePage().name) + "-" + stamp() + ".png";
            storage.writeExport(name, "image/png", out.toByteArray()); Toast.makeText(this, "PNG exported to exports folder", Toast.LENGTH_LONG).show();
        } catch(Exception e) { showError("PNG export failed", e); }
    }
    private void exportPdf(boolean allPages) {
        if (!storage.isConnected()) { Toast.makeText(this, "Choose storage folder first", Toast.LENGTH_SHORT).show(); return; }
        try {
            PdfDocument pdf = new PdfDocument();
            if (allPages) {
                InkModel.Page old = workspace.activePage();
                int pageNo = 1;
                for (String pid: workspace.activeNotebook().pageIds) {
                    InkModel.Page p = workspace.pageById(pid); if (p == null) continue;
                    drawingView.setPage(p);
                    Bitmap bmp = drawingView.renderPageBitmap();
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder((int)DrawingView.PAGE_W, (int)DrawingView.PAGE_H, pageNo++).create();
                    PdfDocument.Page page = pdf.startPage(info); Canvas c = page.getCanvas(); c.drawBitmap(bmp, 0, 0, null); pdf.finishPage(page);
                }
                drawingView.setPage(old);
            } else {
                Bitmap bmp = drawingView.renderPageBitmap();
                PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder((int)DrawingView.PAGE_W, (int)DrawingView.PAGE_H, 1).create();
                PdfDocument.Page page = pdf.startPage(info); Canvas c = page.getCanvas(); c.drawBitmap(bmp, 0, 0, null); pdf.finishPage(page);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(); pdf.writeTo(out); pdf.close();
            String name = safeFileName(allPages ? workspace.activeNotebook().name : workspace.activePage().name) + "-" + stamp() + ".pdf";
            storage.writeExport(name, "application/pdf", out.toByteArray()); Toast.makeText(this, "PDF exported to exports folder", Toast.LENGTH_LONG).show();
        } catch(Exception e) { showError("PDF export failed", e); }
    }
    private String stamp() { return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()); }
    private String safeFileName(String s) { return (s == null ? "page" : s.replaceAll("[^a-zA-Z0-9._-]", "_")).replaceAll("_+", "_"); }


    private void importPdfAsNotebook(Uri uri) throws Exception {
        ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "r");
        if (pfd == null) throw new IllegalStateException("Unable to open PDF");
        PdfRenderer renderer = new PdfRenderer(pfd);
        if (renderer.getPageCount() <= 0) { renderer.close(); pfd.close(); return; }
        InkModel.Notebook nb = workspace.newNotebook("Imported PDF " + stamp());
        for (int i = 0; i < renderer.getPageCount(); i++) {
            InkModel.Page target = (i == 0) ? workspace.activePage() : workspace.newPage();
            target.name = "PDF Page " + (i + 1);
            target.template = "Plain";
            target.elements.clear();
            target.layers.clear();
            InkModel.Layer pdfLayer = new InkModel.Layer("pdf-bg", "PDF Background");
            pdfLayer.locked = true;
            InkModel.Layer inkLayer = new InkModel.Layer("base", "Annotations");
            target.layers.add(pdfLayer); target.layers.add(inkLayer); target.activeLayerId = "base";
            PdfRenderer.Page pdfPage = renderer.openPage(i);
            int renderW = Math.max(1, pdfPage.getWidth() * 2);
            int renderH = Math.max(1, pdfPage.getHeight() * 2);
            Bitmap raw = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888);
            Canvas rawCanvas = new Canvas(raw); rawCanvas.drawColor(Color.WHITE);
            pdfPage.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            pdfPage.close();
            Bitmap pageBmp = Bitmap.createBitmap((int)DrawingView.PAGE_W, (int)DrawingView.PAGE_H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(pageBmp); c.drawColor(Color.WHITE);
            float fit = Math.min(DrawingView.PAGE_W / raw.getWidth(), DrawingView.PAGE_H / raw.getHeight());
            float w = raw.getWidth() * fit, h = raw.getHeight() * fit;
            android.graphics.RectF dst = new android.graphics.RectF((DrawingView.PAGE_W-w)/2f, (DrawingView.PAGE_H-h)/2f, (DrawingView.PAGE_W+w)/2f, (DrawingView.PAGE_H+h)/2f);
            c.drawBitmap(raw, null, dst, null); raw.recycle();
            InkModel.Element bg = new InkModel.Element("image");
            bg.layerId = "pdf-bg"; bg.tool = "PDF Background"; bg.mimeType = "image/png"; bg.base64Data = bitmapToBase64(pageBmp); bg.x1 = 0; bg.y1 = 0; bg.x2 = DrawingView.PAGE_W; bg.y2 = DrawingView.PAGE_H;
            target.elements.add(bg); pageBmp.recycle();
            target.updatedAt = System.currentTimeMillis();
        }
        renderer.close(); pfd.close();
        workspace.activeNotebookId = nb.id;
        if (!nb.pageIds.isEmpty()) workspace.activePageId = nb.pageIds.get(0);
        drawingView.setPage(workspace.activePage()); refreshAllUi(); saveNow(true);
        Toast.makeText(this, "PDF imported as annotatable notebook", Toast.LENGTH_LONG).show();
    }

    private String bitmapToBase64(Bitmap bmp) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 96, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    private void runOcrOnPage() {
        try {
            updateStorageStatus("OCR running...");
            Bitmap bmp = drawingView.renderPageBitmap();
            InputImage image = InputImage.fromBitmap(bmp, 0);
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
                    .addOnSuccessListener(result -> {
                        String text = result.getText();
                        workspace.activePage().ocrText = text == null ? "" : text;
                        workspace.activePage().updatedAt = System.currentTimeMillis();
                        scheduleSave(); updateStorageStatus("OCR saved");
                        showOcrResult(workspace.activePage().ocrText);
                    })
                    .addOnFailureListener(e -> { updateStorageStatus("OCR error"); showError("OCR failed", new Exception(e)); });
        } catch(Exception e) { showError("OCR failed", e); }
    }

    private void showOcrResult(String text) {
        ScrollView scroll = new ScrollView(this); TextView tv = label(text == null || text.isEmpty() ? "No text detected" : text); tv.setTextIsSelectable(true); tv.setPadding(18,18,18,18); scroll.addView(tv);
        new AlertDialog.Builder(this).setTitle("OCR text for this page").setView(scroll).setPositiveButton("Close", null).show();
    }

    private void showAudioDialog() {
        String[] items = new String[]{ recording ? "Stop recording" : "Start recording", "Play latest clip", "Show linked stroke count" };
        new AlertDialog.Builder(this).setTitle("Audio-linked strokes").setItems(items, (d, which) -> {
            if (which == 0) { if (recording) stopRecording(); else startRecording(); }
            else if (which == 1) playLatestAudioClip();
            else showLinkedStrokeCount();
        }).setPositiveButton("Close", null).show();
    }

    private void startRecording() {
        if (!storage.isConnected()) { Toast.makeText(this, "Choose storage folder first", Toast.LENGTH_SHORT).show(); return; }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 80); return; }
        try {
            activeAudioClip = new InkModel.AudioClip();
            activeAudioClip.id = InkModel.id(); activeAudioClip.name = "Audio " + stamp(); activeAudioClip.startedAt = System.currentTimeMillis();
            Uri audioUri = storage.createAudioFile(activeAudioClip.name + ".m4a"); activeAudioClip.uri = audioUri.toString();
            workspace.activePage().audioClips.add(activeAudioClip);
            audioPfd = getContentResolver().openFileDescriptor(audioUri, "w");
            if (audioPfd == null) throw new IllegalStateException("Unable to create audio file");
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setAudioSamplingRate(44100);
            recorder.setOutputFile(audioPfd.getFileDescriptor());
            recorder.prepare(); recorder.start(); recording = true; audioBtn.setText("Stop Audio");
            drawingView.setAudioCapture(activeAudioClip.id, activeAudioClip.startedAt, true);
            updateStorageStatus("Recording audio"); Toast.makeText(this, "Recording started. Strokes are linked to this clip.", Toast.LENGTH_SHORT).show();
        } catch(Exception e) { recording = false; drawingView.setAudioCapture(null, 0, false); showError("Audio recording failed", e); }
    }

    private void stopRecording() {
        try { if (recorder != null) { recorder.stop(); recorder.release(); } } catch(Exception ignored) { try { if (recorder != null) recorder.release(); } catch(Exception ignored2) {} }
        try { if (audioPfd != null) audioPfd.close(); } catch(Exception ignored) {}
        recorder = null; audioPfd = null; recording = false; if (audioBtn != null) audioBtn.setText("Audio");
        if (activeAudioClip != null) { activeAudioClip.durationMs = Math.max(0, System.currentTimeMillis() - activeAudioClip.startedAt); }
        drawingView.setAudioCapture(null, 0, false); updateStorageStatus("Audio saved"); scheduleSave();
    }

    private void playLatestAudioClip() {
        try {
            if (workspace.activePage().audioClips.isEmpty()) { Toast.makeText(this, "No audio clips on this page", Toast.LENGTH_SHORT).show(); return; }
            InkModel.AudioClip clip = workspace.activePage().audioClips.get(workspace.activePage().audioClips.size()-1);
            MediaPlayer player = new MediaPlayer(); player.setDataSource(this, Uri.parse(clip.uri)); player.setOnCompletionListener(MediaPlayer::release); player.prepare(); player.start();
            Toast.makeText(this, "Playing " + clip.name, Toast.LENGTH_SHORT).show();
        } catch(Exception e) { showError("Audio playback failed", e); }
    }

    private void showLinkedStrokeCount() {
        int linked = 0;
        for (InkModel.Element e: workspace.activePage().elements) if (e.audioClipId != null && !e.audioClipId.isEmpty()) linked++;
        new AlertDialog.Builder(this).setTitle("Audio links").setMessage("Audio clips on this page: " + workspace.activePage().audioClips.size() + "\nStrokes/objects linked to audio: " + linked).setPositiveButton("OK", null).show();
    }

    private void showGeometryDialog() {
        String[] items = new String[]{"Group lasso selection", "Ungroup selection", "Align left", "Align top", "Distribute horizontally", "Add compass circle", "Ruler calibration note"};
        new AlertDialog.Builder(this).setTitle("Lasso and geometry").setItems(items, (d, which) -> {
            if (which == 0) drawingView.groupSelection();
            else if (which == 1) drawingView.ungroupSelection();
            else if (which == 2) drawingView.alignSelection("left");
            else if (which == 3) drawingView.alignSelection("top");
            else if (which == 4) drawingView.distributeSelectionHorizontally();
            else if (which == 5) drawingView.addCompassCircle();
            else new AlertDialog.Builder(this).setTitle("Calibration").setMessage("Native pages use the same A4 canvas model as InkForge: 1240 × 1754 px. Use exported A4 PDF output to verify physical scale. A dedicated calibration wizard can be refined after MatePad testing.").setPositiveButton("OK", null).show();
            scheduleSave();
        }).setPositiveButton("Close", null).show();
    }

    private void showPenInfo() {
        new AlertDialog.Builder(this).setTitle("Pen and shape tools")
                .setMessage("Ballpoint is steady. Fountain and Brush react more to pressure. Calligraphy uses a square nib. Pencil and Charcoal are lighter/textured. Marker is thicker. Highlighter is transparent. Neon adds glow. Dashed and Dotted use patterned strokes. Select moves objects. Lasso selects multiple objects. Shape tools create editable native objects. Compass creates circles. Text and Sticky add typed notes. PDF import creates locked PDF background layers with annotation layers above. OCR scans the rendered current page. Audio records clips and links strokes made during recording to the clip timeline.")
                .setPositiveButton("OK", null).show();
    }
    private void showError(String title, Exception e) { new AlertDialog.Builder(this).setTitle(title).setMessage(e.getClass().getSimpleName() + ": " + e.getMessage()).setPositiveButton("OK", null).show(); }
    private void hideSystemBars() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) { c.hide(WindowInsets.Type.systemBars()); c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
        } else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override protected void onPause() { super.onPause(); if (recording) stopRecording(); saveNow(false); }
}
