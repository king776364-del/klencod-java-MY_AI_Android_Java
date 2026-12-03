package com.mohammed.myai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.MessageViewHolder> {

    private final List<ChatMessage> messages;

    public ChatAdapter(List<ChatMessage> messages) {
        this.messages = messages;
    }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_message, parent, false);
        return new MessageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
        ChatMessage msg = messages.get(position);
        if (msg.isUser()) {
            holder.layoutUser.setVisibility(View.VISIBLE);
            holder.layoutAi.setVisibility(View.GONE);
            holder.tvUserMessage.setText(msg.getText());
        } else {
            holder.layoutAi.setVisibility(View.VISIBLE);
            holder.layoutUser.setVisibility(View.GONE);

            String fullText = msg.getText();
            holder.tvAiMessage.setText(formatDisplayText(fullText));

            holder.btnCopyReply.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) v.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    ClipData clip = ClipData.newPlainText("MY AI Reply", fullText);
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(v.getContext(), "تم نسخ الرد", Toast.LENGTH_SHORT).show();
                }
            });

            ExtractedBlock block = extractCodeBlock(fullText);
            if (block != null) {
                holder.btnSaveFile.setVisibility(View.VISIBLE);
                holder.btnSaveZip.setVisibility(View.VISIBLE);

                holder.btnSaveFile.setOnClickListener(v ->
                        saveBytesToDownloads(
                                v.getContext(),
                                block.content.getBytes(StandardCharsets.UTF_8),
                                "my_ai_output_" + (position + 1) + "." + block.extension,
                                getMimeType(block.extension)
                        ));

                holder.btnSaveZip.setOnClickListener(v -> {
                    byte[] zipBytes = buildZipArchive(
                            "my_ai_project_" + (position + 1),
                            "index." + block.extension,
                            block.content.getBytes(StandardCharsets.UTF_8)
                    );
                    if (zipBytes != null) {
                        saveBytesToDownloads(
                                v.getContext(),
                                zipBytes,
                                "my_ai_project_" + (position + 1) + ".zip",
                                "application/zip"
                        );
                    } else {
                        Toast.makeText(v.getContext(), "تعذر إنشاء ملف ZIP", Toast.LENGTH_SHORT).show();
                    }
                });

                if ("svg".equalsIgnoreCase(block.extension) || "html".equalsIgnoreCase(block.extension)) {
                    holder.webPreview.setVisibility(View.VISIBLE);
                    WebSettings settings = holder.webPreview.getSettings();
                    settings.setJavaScriptEnabled(true);
                    String htmlContent = "svg".equalsIgnoreCase(block.extension)
                            ? "<!DOCTYPE html><html><body style='margin:0;display:flex;align-items:center;justify-content:center;height:100%;background:#0f172a;'>" + block.content + "</body></html>"
                            : block.content;
                    holder.webPreview.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null);
                } else {
                    holder.webPreview.setVisibility(View.GONE);
                }
            } else {
                holder.btnSaveFile.setVisibility(View.GONE);
                holder.btnSaveZip.setVisibility(View.GONE);
                holder.webPreview.setVisibility(View.GONE);
            }
        }
    }

    private byte[] buildZipArchive(String folderName, String innerFileName, byte[] contentBytes) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {
            ZipEntry entry = new ZipEntry(folderName + "/" + innerFileName);
            zos.putNextEntry(entry);
            zos.write(contentBytes);
            zos.closeEntry();
            zos.finish();
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private String formatDisplayText(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replace("**", "");
        cleaned = cleaned.replaceAll("(?m)^#{1,6}\\s*", "");
        return cleaned.trim();
    }

    private ExtractedBlock extractCodeBlock(String text) {
        if (text == null) return null;
        String bt = String.valueOf((char) 96);
        String fence = bt + bt + bt;
        String regex = fence + "([a-zA-Z0-9_-]*)\\s*\\n([\\s\\S]*?)" + fence;
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            String lang = matcher.group(1).trim().toLowerCase();
            String code = matcher.group(2).trim();
            String ext = mapExtension(lang, code);
            return new ExtractedBlock(code, ext);
        }
        return null;
    }

    private String mapExtension(String lang, String code) {
        if (lang.contains("svg") || code.trim().startsWith("<svg")) return "svg";
        if (lang.contains("html") || code.trim().startsWith("<!DOCTYPE") || code.trim().startsWith("<html")) return "html";
        if (lang.contains("py")) return "py";
        if (lang.contains("js")) return "js";
        if (lang.contains("java")) return "java";
        if (lang.contains("xml")) return "xml";
        if (lang.contains("json")) return "json";
        if (lang.contains("css")) return "css";
        return lang.isEmpty() ? "txt" : lang;
    }

    private String getMimeType(String ext) {
        if ("svg".equalsIgnoreCase(ext)) return "image/svg+xml";
        if ("html".equalsIgnoreCase(ext)) return "text/html";
        if ("json".equalsIgnoreCase(ext)) return "application/json";
        if ("xml".equalsIgnoreCase(ext)) return "application/xml";
        return "text/plain";
    }

    private void saveBytesToDownloads(Context context, byte[] bytes, String fileName, String mimeType) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MY_AI");

                Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    Toast.makeText(context, "تعذر إنشاء الملف في التنزيلات", Toast.LENGTH_SHORT).show();
                    return;
                }
                try (OutputStream os = context.getContentResolver().openOutputStream(uri)) {
                    if (os != null) {
                        os.write(bytes);
                    }
                }
                Toast.makeText(context, "تم الحفظ في Download/MY_AI/" + fileName, Toast.LENGTH_LONG).show();
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MY_AI");
                if (!dir.exists() && !dir.mkdirs()) {
                    Toast.makeText(context, "تعذر إنشاء مجلد الحفظ", Toast.LENGTH_SHORT).show();
                    return;
                }
                File outFile = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    fos.write(bytes);
                }
                Toast.makeText(context, "تم الحفظ في: " + outFile.getAbsolutePath(), Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(context, "خطأ أثناء الحفظ: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class ExtractedBlock {
        final String content;
        final String extension;

        ExtractedBlock(String content, String extension) {
            this.content = content;
            this.extension = extension;
        }
    }

    static class MessageViewHolder extends RecyclerView.ViewHolder {
        LinearLayout layoutUser, layoutAi;
        TextView tvUserMessage, tvAiMessage;
        WebView webPreview;
        Button btnSaveFile, btnSaveZip, btnCopyReply;

        MessageViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutUser = itemView.findViewById(R.id.layoutUser);
            layoutAi = itemView.findViewById(R.id.layoutAi);
            tvUserMessage = itemView.findViewById(R.id.tvUserMessage);
            tvAiMessage = itemView.findViewById(R.id.tvAiMessage);
            webPreview = itemView.findViewById(R.id.webPreview);
            btnSaveFile = itemView.findViewById(R.id.btnSaveFile);
            btnSaveZip = itemView.findViewById(R.id.btnSaveZip);
            btnCopyReply = itemView.findViewById(R.id.btnCopyReply);
        }
    }
}
