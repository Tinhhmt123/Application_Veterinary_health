package com.example.healthy_pet.ui.ai;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.example.healthy_pet.R;
import com.example.healthy_pet.api.AiPetApi;
import com.example.healthy_pet.api.RetrofitClient;
import com.example.healthy_pet.utils.InfoHintHelper;
import com.example.healthy_pet.utils.SessionManager;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Màn hình Chat AI Thú Y chuẩn Google Stitch (chataithuy_update2.html).
 * Tương thích hoàn toàn Light Mode & Dark Mode, có Header quay lại, chip gợi ý nhanh và nút (i).
 */
public class AiPetFragment extends Fragment {

    private LinearLayout messageContainer;
    private ScrollView scrollMessages;
    private EditText edtMessage;
    private Button btnSend;

    private boolean isSending = false;
    private TextView loadingMessage;

    public AiPetFragment() {
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_ai_pet, container, false);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        messageContainer = view.findViewById(R.id.messageContainer);
        scrollMessages = view.findViewById(R.id.scrollMessages);
        edtMessage = view.findViewById(R.id.edtMessage);
        btnSend = view.findViewById(R.id.btnSend);

        SessionManager session = new SessionManager(requireContext());
        boolean isAdminRole = "ADMIN".equalsIgnoreCase(session.getRole());

        View headerAi = view.findViewById(R.id.headerAiPet);
        if (headerAi != null && isAdminRole) {
            headerAi.setBackgroundColor(
                    ContextCompat.getColor(requireContext(), R.color.stitch_header_admin));
        }

        View btnAiBack = view.findViewById(R.id.btnAiBack);
        if (btnAiBack != null) {
            btnAiBack.setOnClickListener(v ->
                    requireActivity().getOnBackPressedDispatcher().onBackPressed());
        }

        View btnInfoAi = view.findViewById(R.id.btnInfoAiPet);
        TextView tvAiDesc = view.findViewById(R.id.tvAiPetDesc);
        InfoHintHelper.attach(
                btnInfoAi,
                tvAiDesc != null ? tvAiDesc.getText() : "Trợ lý chăm sóc sức khỏe thú cưng.",
                isAdminRole,
                true
        );

        bindQuickSuggestionChip(view.findViewById(R.id.btnAiSuggest1),
                "Chó bỏ ăn, mệt mỏi thì cần kiểm tra và sơ cứu như thế nào?");
        bindQuickSuggestionChip(view.findViewById(R.id.btnAiSuggest2),
                "Lịch tiêm phòng cơ bản cho mèo con gồm những mũi nào?");
        bindQuickSuggestionChip(view.findViewById(R.id.btnAiSuggest3),
                "Gợi ý khẩu phần ăn lành mạnh theo cân nặng cho thú cưng?");

        addBotMessage(
                "Xin chào! Mình là AI Bác Sĩ Thú Y của Healthy Pet.\n"
                        + "Bạn có thể chọn câu hỏi gợi ý phía trên hoặc nhập triệu chứng, dinh dưỡng, lịch tiêm phòng của bé bên dưới nhé!"
        );

        btnSend.setOnClickListener(v -> sendMessage());

        edtMessage.setOnEditorActionListener((v, actionId, event) -> {
            sendMessage();
            return true;
        });
    }

    private void bindQuickSuggestionChip(@Nullable View chipView, @NonNull String prompt) {
        if (chipView == null) return;
        chipView.setOnClickListener(v -> {
            if (isSending || edtMessage == null) return;
            edtMessage.setText(prompt);
            sendMessage();
        });
    }

    private void sendMessage() {
        if (isSending) return;

        String message = edtMessage.getText().toString().trim();
        if (message.isEmpty()) {
            android.widget.Toast.makeText(getContext(), "Vui lòng nhập câu hỏi trước khi gửi", android.widget.Toast.LENGTH_SHORT).show();
            edtMessage.requestFocus();
            return;
        }

        addUserMessage(message);

        edtMessage.setText("");
        hideKeyboard();

        loadingMessage = addBotMessage("AI Thú Y đang phân tích câu hỏi...");

        isSending = true;
        btnSend.setEnabled(false);
        btnSend.setAlpha(0.6f);

        AiPetApi.ChatRequest request = new AiPetApi.ChatRequest(message);

        RetrofitClient.getAiPetApi()
                .sendMessage(request)
                .enqueue(new Callback<AiPetApi.ChatResponse>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<AiPetApi.ChatResponse> call,
                            @NonNull Response<AiPetApi.ChatResponse> response) {
                        if (!isAdded()) return;

                        removeLoadingMessage();

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().getReply() != null
                                && !response.body().getReply().trim().isEmpty()) {
                            addBotMessage(response.body().getReply());
                        } else {
                            String errorMessage;
                            switch (response.code()) {
                                case 400:
                                    errorMessage = "Câu hỏi không hợp lệ. Vui lòng thử lại.";
                                    break;
                                case 404:
                                    errorMessage = "Không tìm thấy API AI trên máy chủ.";
                                    break;
                                case 502:
                                case 503:
                                case 504:
                                    errorMessage = "Dịch vụ AI hiện đang bận. Bạn vui lòng thử lại sau.";
                                    break;
                                default:
                                    errorMessage = "Không thể nhận phản hồi từ máy chủ. Mã lỗi: "
                                            + response.code();
                                    break;
                            }
                            addBotMessage(errorMessage);
                        }

                        finishSending();
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<AiPetApi.ChatResponse> call,
                            @NonNull Throwable t) {
                        if (!isAdded()) return;

                        removeLoadingMessage();

                        addBotMessage(
                                "Không thể kết nối đến máy chủ AI.\n\n"
                                        + "Bạn hãy kiểm tra:\n"
                                        + "• Backend Spring Boot đã chạy chưa?\n"
                                        + "• Điện thoại và máy tính có cùng Wi-Fi không?\n"
                                        + "• Địa chỉ IP trong file .env có khớp IPv4 hiện tại không?\n\n"
                                        + "Chi tiết: " + t.getMessage()
                        );

                        finishSending();
                    }
                });
    }

    private void finishSending() {
        isSending = false;
        if (btnSend != null) {
            btnSend.setEnabled(true);
            btnSend.setAlpha(1f);
        }
    }

    private TextView addUserMessage(String message) {
        return addMessage(message, true);
    }

    private TextView addBotMessage(String message) {
        return addMessage(message, false);
    }

    private TextView addMessage(String message, boolean isUser) {
        if (getContext() == null || messageContainer == null) {
            return null;
        }

        Context ctx = requireContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int padH = Math.round(14 * density);
        int padV = Math.round(11 * density);

        TextView textView = new TextView(ctx);
        textView.setText(message);
        textView.setTextSize(14.5f);
        textView.setLineSpacing(2 * density, 1f);
        textView.setPadding(padH, padV, padH, padV);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        int sideGap = Math.round(52 * density);
        int vMargin = Math.round(5 * density);

        if (isUser) {
            params.gravity = Gravity.END;
            params.setMargins(sideGap, vMargin, Math.round(4 * density), vMargin);
            textView.setBackgroundResource(R.drawable.bg_ai_user_message);
            textView.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_chat_user_text));
        } else {
            params.gravity = Gravity.START;
            params.setMargins(Math.round(4 * density), vMargin, sideGap, vMargin);
            textView.setBackgroundResource(R.drawable.bg_ai_bot_message);
            textView.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface));
        }

        textView.setLayoutParams(params);
        messageContainer.addView(textView);
        scrollToBottom();
        return textView;
    }

    private void removeLoadingMessage() {
        if (loadingMessage != null && messageContainer != null) {
            messageContainer.removeView(loadingMessage);
            loadingMessage = null;
        }
    }

    private void scrollToBottom() {
        if (scrollMessages != null) {
            scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void hideKeyboard() {
        if (getContext() != null && edtMessage != null) {
            InputMethodManager imm = (InputMethodManager) requireContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(edtMessage.getWindowToken(), 0);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        messageContainer = null;
        scrollMessages = null;
        edtMessage = null;
        btnSend = null;
        loadingMessage = null;
    }
}
