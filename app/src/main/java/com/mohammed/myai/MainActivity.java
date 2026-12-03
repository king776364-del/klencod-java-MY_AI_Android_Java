package com.mohammed.myai;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String DEFAULT_SERVER_URL = "https://my-ai-mohammed.wnx101020.workers.dev";
    private static final String DEFAULT_MODEL = "my-ai-private-core";
    private static final String DEVELOPER_WHATSAPP_URL = "https://wa.me/967784797820";
    private static final String PREFS_NAME = "my_ai_prefs";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String KEY_MODEL_NAME = "model_name";

    private RecyclerView recyclerView;
    private EditText etMessage;
    private TextView tvAttachmentBadge;
    private Button btnSend, btnClear, btnAttach, btnModel;

    private final List<ChatMessage> messageList = new ArrayList<>();
    private ChatAdapter chatAdapter;
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String attachedFileContent = null;
    private String attachedFileName = null;
    private String attachedImageBase64 = null;
    private String attachedImageMime = "image/jpeg";

    private final ActivityResultLauncher<String[]> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handlePickedFile);

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::handlePickedImage);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        recyclerView = findViewById(R.id.recyclerView);
        etMessage = findViewById(R.id.etMessage);
        tvAttachmentBadge = findViewById(R.id.tvAttachmentBadge);
        btnSend = findViewById(R.id.btnSend);
        btnClear = findViewById(R.id.btnClear);
        btnAttach = findViewById(R.id.btnAttach);
        btnModel = findViewById(R.id.btnModel);

        if (btnAttach != null) {
            btnAttach.setText("+");
        }

        chatAdapter = new ChatAdapter(messageList);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(chatAdapter);

        addWelcomeMessage();

        btnSend.setOnClickListener(v -> sendMessage());
        btnClear.setOnClickListener(v -> {
            messageList.clear();
            clearAttachments();
            chatAdapter.notifyDataSetChanged();
            addWelcomeMessage();
            Toast.makeText(this, "تم مسح المحادثة", Toast.LENGTH_SHORT).show();
        });

        if (tvAttachmentBadge != null) {
            tvAttachmentBadge.setOnClickListener(v -> {
                clearAttachments();
                Toast.makeText(this, "تمت إزالة المرفق", Toast.LENGTH_SHORT).show();
            });
        }

        btnAttach.setOnClickListener(v -> showPlusAttachmentMenu());
        btnModel.setOnClickListener(v -> showModelAndServerDialog());
    }

    private void showPlusAttachmentMenu() {
        String[] options = new String[]{
                "اختيار صورة",
                "اختيار ملف"
        };
        new AlertDialog.Builder(this)
                .setTitle("إضافة إلى المحادثة")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        imagePickerLauncher.launch("image/*");
                    } else if (which == 1) {
                        filePickerLauncher.launch(new String[]{"text/*", "application/json", "application/xml", "application/pdf", "*/*"});
                    }
                })
                .show();
    }

    private void clearAttachments() {
        attachedFileContent = null;
        attachedFileName = null;
        attachedImageBase64 = null;
        attachedImageMime = "image/jpeg";
        etMessage.setHint(getString(R.string.hint_message));
        if (tvAttachmentBadge != null) {
            tvAttachmentBadge.setText("");
            tvAttachmentBadge.setVisibility(View.GONE);
        }
    }

    private void setAttachmentUi(String label) {
        etMessage.setHint(label + " — اكتب سؤالك...");
        if (tvAttachmentBadge != null) {
            tvAttachmentBadge.setText(label + "  (اضغط للإزالة)");
            tvAttachmentBadge.setVisibility(View.VISIBLE);
        }
    }

    private void handlePickedImage(Uri uri) {
        if (uri == null) return;
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) {
                Toast.makeText(this, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show();
                return;
            }
            Bitmap bitmap = BitmapFactory.decodeStream(is);
            is.close();
            if (bitmap == null) {
                Toast.makeText(this, "الصورة غير مدعومة", Toast.LENGTH_SHORT).show();
                return;
            }

            int maxDim = 1280;
            int w = bitmap.getWidth();
            int h = bitmap.getHeight();
            if (w > maxDim || h > maxDim) {
                float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
                bitmap = Bitmap.createScaledBitmap(bitmap, Math.round(w * ratio), Math.round(h * ratio), true);
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos);
            attachedImageBase64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
            attachedImageMime = "image/jpeg";
            attachedFileContent = null;
            attachedFileName = "صورة مرفقة";

            setAttachmentUi("صورة مرفقة");
            Toast.makeText(this, "تم إرفاق الصورة", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر إرفاق الصورة", Toast.LENGTH_SHORT).show();
        }
    }

    private void handlePickedFile(Uri uri) {
        if (uri == null) return;
        try {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }

            String name = uri.getLastPathSegment();
            if (name == null || name.isEmpty()) {
                name = "attached_file.txt";
            }

            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) {
                Toast.makeText(this, "تعذر قراءة الملف المحدد", Toast.LENGTH_SHORT).show();
                return;
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            int maxChars = 12000;
            while ((line = reader.readLine()) != null) {
                if (sb.length() + line.length() > maxChars) {
                    sb.append("\n...[تم اقتطاع باقي الملف للحفاظ على سرعة الاستجابة]");
                    break;
                }
                sb.append(line).append("\n");
            }
            reader.close();

            attachedImageBase64 = null;
            attachedFileName = name;
            attachedFileContent = sb.toString();

            setAttachmentUi("ملف مرفق: " + name);
            Toast.makeText(this, "تم إرفاق الملف: " + name, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر قراءة الملف", Toast.LENGTH_SHORT).show();
        }
    }

    private void openDeveloperWhatsApp() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(DEVELOPER_WHATSAPP_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح رابط الوتساب", Toast.LENGTH_SHORT).show();
        }
    }

    private void showModelAndServerDialog() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String currentUrl = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        final TextView tvWhatsAppContact = new TextView(this);
        tvWhatsAppContact.setText("المطور: محمد الحطامي — تواصل عبر واتساب");
        tvWhatsAppContact.setTextColor(Color.parseColor("#25D366"));
        tvWhatsAppContact.setTextSize(15f);
        tvWhatsAppContact.setGravity(Gravity.START);
        tvWhatsAppContact.setPaintFlags(tvWhatsAppContact.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        tvWhatsAppContact.setClickable(true);
        tvWhatsAppContact.setFocusable(true);
        int vPad = (int) (12 * getResources().getDisplayMetrics().density);
        tvWhatsAppContact.setPadding(0, vPad, 0, vPad);
        tvWhatsAppContact.setOnClickListener(v -> openDeveloperWhatsApp());
        container.addView(tvWhatsAppContact);

        final EditText inputUrl = new EditText(this);
        inputUrl.setHint("رابط الخادم");
        inputUrl.setText(currentUrl);
        container.addView(inputUrl);

        new AlertDialog.Builder(this)
                .setTitle("إعداد النموذج والخادم")
                .setView(container)
                .setPositiveButton("حفظ", (dialog, which) -> {
                    String urlVal = inputUrl.getText().toString().trim();
                    if (urlVal.isEmpty()) urlVal = DEFAULT_SERVER_URL;
                    prefs.edit()
                            .putString(KEY_MODEL_NAME, DEFAULT_MODEL)
                            .putString(KEY_SERVER_URL, urlVal)
                            .apply();
                    Toast.makeText(this, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void addWelcomeMessage() {
        messageList.add(new ChatMessage(getString(R.string.welcome_message), false));
        chatAdapter.notifyItemInserted(messageList.size() - 1);
    }

    private void sendMessage() {
        String userText = etMessage.getText().toString().trim();
        boolean hasImage = attachedImageBase64 != null;
        boolean hasFile = attachedFileContent != null;

        if (userText.isEmpty() && !hasImage && !hasFile) {
            return;
        }

        String finalPrompt;
        String displayUserMsg;
        String outgoingImageB64 = attachedImageBase64;
        String outgoingImageMime = attachedImageMime;

        if (hasImage) {
            String q = userText.isEmpty() ? "حلل هذه الصورة واشرح محتواها." : userText;
            finalPrompt = q;
            displayUserMsg = q + "\n[صورة مرفقة]";
        } else if (hasFile) {
            String q = userText.isEmpty() ? "حلل هذا الملف ونفذ المطلوب بناءً عليه." : userText;
            finalPrompt = q + "\n\n--- محتوى الملف المرفق (" + attachedFileName + ") ---\n" + attachedFileContent;
            displayUserMsg = q + "\n[ملف مرفق: " + attachedFileName + "]";
        } else {
            finalPrompt = userText;
            displayUserMsg = userText;
        }

        clearAttachments();
        etMessage.setText("");
        btnSend.setEnabled(false);

        messageList.add(new ChatMessage(displayUserMsg, true));
        chatAdapter.notifyItemInserted(messageList.size() - 1);
        recyclerView.scrollToPosition(messageList.size() - 1);

        int loadingIndex = messageList.size();
        messageList.add(new ChatMessage("جاري التفكير...", false));
        chatAdapter.notifyItemInserted(loadingIndex);
        recyclerView.scrollToPosition(loadingIndex);

        executorService.execute(() -> {
            String responseText = callMyAiServer(finalPrompt, outgoingImageB64, outgoingImageMime);
            mainHandler.post(() -> {
                if (loadingIndex < messageList.size()) {
                    messageList.get(loadingIndex).setText(responseText);
                    chatAdapter.notifyItemChanged(loadingIndex);
                    recyclerView.scrollToPosition(loadingIndex);
                }
                btnSend.setEnabled(true);
            });
        });
    }

    private String callMyAiServer(String prompt, String imageBase64, String imageMime) {
        HttpURLConnection conn = null;
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            String serverUrl = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL);
            String modelName = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL);

            URL url = new URL(serverUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(25000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);

            JSONArray historyArr = new JSONArray();
            int startIdx = Math.max(0, messageList.size() - 8);
            for (int i = startIdx; i < messageList.size(); i++) {
                ChatMessage m = messageList.get(i);
                String t = m.getText();
                if (t == null || t.isEmpty() || "جاري التفكير...".equals(t)) continue;
                JSONObject item = new JSONObject();
                item.put("role", m.isUser() ? "user" : "model");
                item.put("text", t);
                historyArr.put(item);
            }

            JSONObject jsonBody = new JSONObject();
            jsonBody.put("prompt", prompt);
            jsonBody.put("model", modelName);
            jsonBody.put("history", historyArr);
            if (imageBase64 != null && !imageBase64.isEmpty()) {
                jsonBody.put("imageBase64", imageBase64);
                jsonBody.put("imageMimeType", imageMime != null ? imageMime : "image/jpeg");
            }

            byte[] input = jsonBody.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(input, 0, input.length);
            }

            int status = conn.getResponseCode();
            InputStream stream = (status >= 200 && status < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            JSONObject jsonResponse = new JSONObject(sb.toString());
            if (jsonResponse.has("reply")) {
                return jsonResponse.getString("reply");
            } else if (jsonResponse.has("error")) {
                return "هذا الخادم خاص بمحمد الحطامي ولا يمكن لأحد استخدامه خارج التطبيق؛ يمكنك التواصل عبر رابط الوتساب من داخل إعدادات التطبيق.";
            } else {
                return "هذا الخادم خاص بمحمد الحطامي ولا يمكن لأحد استخدامه خارج التطبيق؛ يمكنك التواصل عبر رابط الوتساب من داخل إعدادات التطبيق.";
            }
        } catch (Exception e) {
            return "هذا الخادم خاص بمحمد الحطامي ولا يمكن لأحد استخدامه خارج التطبيق؛ يمكنك التواصل عبر رابط الوتساب من داخل إعدادات التطبيق.";
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdownNow();
    }
}