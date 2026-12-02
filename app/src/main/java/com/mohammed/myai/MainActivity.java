package com.mohammed.myai;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.io.BufferedReader;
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

    private static final String SERVER_URL = "https://my-ai-mohammed.wnx101020.workers.dev";

    private RecyclerView recyclerView;
    private EditText etMessage;
    private Button btnSend;
    private Button btnClear;

    private final List<ChatMessage> messageList = new ArrayList<>();
    private ChatAdapter chatAdapter;
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        recyclerView = findViewById(R.id.recyclerView);
        etMessage = findViewById(R.id.etMessage);
        btnSend = findViewById(R.id.btnSend);
        btnClear = findViewById(R.id.btnClear);

        chatAdapter = new ChatAdapter(messageList);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(chatAdapter);

        addWelcomeMessage();

        btnSend.setOnClickListener(v -> sendMessage());
        btnClear.setOnClickListener(v -> {
            messageList.clear();
            chatAdapter.notifyDataSetChanged();
            addWelcomeMessage();
            Toast.makeText(this, "تم مسح المحادثة", Toast.LENGTH_SHORT).show();
        });
    }

    private void addWelcomeMessage() {
        messageList.add(new ChatMessage(getString(R.string.welcome_message), false));
        chatAdapter.notifyItemInserted(messageList.size() - 1);
    }

    private void sendMessage() {
        String prompt = etMessage.getText().toString().trim();
        if (prompt.isEmpty()) {
            return;
        }

        etMessage.setText("");
        btnSend.setEnabled(false);

        messageList.add(new ChatMessage(prompt, true));
        chatAdapter.notifyItemInserted(messageList.size() - 1);
        recyclerView.scrollToPosition(messageList.size() - 1);

        int loadingIndex = messageList.size();
        messageList.add(new ChatMessage("جاري التفكير...", false));
        chatAdapter.notifyItemInserted(loadingIndex);
        recyclerView.scrollToPosition(loadingIndex);

        executorService.execute(() -> {
            String responseText = callMyAiServer(prompt);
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

    private String callMyAiServer(String prompt) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(SERVER_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            conn.setDoOutput(true);

            JSONObject jsonBody = new JSONObject();
            jsonBody.put("prompt", prompt);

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
                return "خطأ من الخادم: " + jsonResponse.getString("error");
            } else {
                return "لم يتم استلام رد مفهوم من الخادم.";
            }
        } catch (Exception e) {
            return "تعذر الاتصال بالخادم: " + e.getMessage();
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