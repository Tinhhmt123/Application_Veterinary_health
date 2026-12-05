package com.example.healthy_pet.ui.medical;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.example.healthy_pet.R;
import com.example.healthy_pet.adapters.MedicalHistoryAdapter;
import com.example.healthy_pet.api.AppointmentMedicalApi;
import com.example.healthy_pet.api.RetrofitClient;
import com.example.healthy_pet.databinding.FragmentMedicalHistoryBinding;
import com.example.healthy_pet.models.MedicalHistory;
import com.example.healthy_pet.repository.MedicalHistoryRepository;
import com.example.healthy_pet.utils.CurrencyUtils;
import com.example.healthy_pet.utils.InfoHintHelper;
import com.example.healthy_pet.utils.SessionManager;
import com.example.healthy_pet.utils.payment.CashPaymentStrategy;
import com.example.healthy_pet.utils.payment.PaymentContext;
import com.example.healthy_pet.utils.payment.PaymentStrategy;
import com.example.healthy_pet.utils.payment.VietQrPaymentStrategy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * [Thành viên 5] Nghiệp vụ 4: Xem Bệnh án, Thống kê Chi phí
 * & Thanh toán Viện phí áp dụng Strategy Pattern (VietQR & Tiền mặt) chuẩn Stitch.
 */
public class MedicalHistoryFragment extends Fragment implements MedicalHistoryAdapter.OnPayClickListener {

    private FragmentMedicalHistoryBinding binding;
    private MedicalHistoryAdapter adapter;
    private final PaymentContext paymentContext = new PaymentContext();
    private final List<MedicalHistory> medicalHistories = new ArrayList<>();
    private AppointmentMedicalApi appointmentApi;
    private SessionManager sessionManager;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        appointmentApi = RetrofitClient.getAppointmentMedicalApi();
        MedicalHistoryRepository.getInstance().initContext(requireContext());
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentMedicalHistoryBinding.inflate(inflater, container, false);

        binding.rvMedicalHistories.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new MedicalHistoryAdapter(medicalHistories, this);
        binding.rvMedicalHistories.setAdapter(adapter);

        boolean isAdminRole = "ADMIN".equalsIgnoreCase(sessionManager.getRole());
        InfoHintHelper.attach(binding.btnInfoMedical, binding.tvModuleDescription.getText(), isAdminRole, true);

        loadMedicalHistoriesAndStats();

        return binding.getRoot();
    }

    /** Cho phép nút Tải lại trên Header góc phải của Page_User đồng bộ danh sách bệnh án. */
    public void reloadFromHeader() {
        if (!isAdded() || binding == null) return;
        loadMedicalHistoriesAndStats();
        Toast.makeText(getContext(), "Đang đồng bộ danh sách bệnh án...", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadMedicalHistoriesAndStats();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private void loadMedicalHistoriesAndStats() {
        Long userId = sessionManager.getUserId();
        boolean isAdmin = "ADMIN".equalsIgnoreCase(sessionManager.getRole());

        medicalHistories.clear();
        if (isAdmin) {
            medicalHistories.addAll(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(null));
        } else {
            medicalHistories.addAll(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(userId));
        }
        updateUiState();

        appointmentApi.getMedicalHistoriesByUser(userId).enqueue(new Callback<List<MedicalHistory>>() {
            @Override
            public void onResponse(@NonNull Call<List<MedicalHistory>> call, @NonNull Response<List<MedicalHistory>> response) {
                if (!isAdded() || binding == null) return;
                if (response.isSuccessful() && response.body() != null) {
                    if (isAdmin) {
                        MedicalHistoryRepository.getInstance().setHistoriesForUser(null, response.body());
                        medicalHistories.clear();
                        medicalHistories.addAll(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(null));
                    } else {
                        MedicalHistoryRepository.getInstance().setHistoriesForUser(userId, response.body());
                        medicalHistories.clear();
                        medicalHistories.addAll(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(userId));
                    }
                    updateUiState();
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<MedicalHistory>> call, @NonNull Throwable t) {
                if (isAdded() && getContext() != null) {
                    Toast.makeText(getContext(), "Không thể đồng bộ bệnh án từ máy chủ", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void updateUiState() {
        if (binding == null) return;

        BigDecimal totalAll = BigDecimal.ZERO;
        BigDecimal totalUnpaid = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        List<MedicalHistory> unpaidHistories = new ArrayList<>();

        for (MedicalHistory h : medicalHistories) {
            if (h == null) continue;
            BigDecimal cost = h.getCost() != null ? h.getCost() : BigDecimal.ZERO;
            totalAll = totalAll.add(cost);
            String st = h.getPaymentStatus() != null ? h.getPaymentStatus().trim().toUpperCase() : "UNPAID";
            if ("PAID".equals(st)) {
                totalPaid = totalPaid.add(cost);
            } else {
                totalUnpaid = totalUnpaid.add(cost);
                unpaidHistories.add(h);
            }
        }

        int unpaidCount = unpaidHistories.size();
        binding.tvTotalStats.setText(CurrencyUtils.formatVND(totalUnpaid));
        if (medicalHistories.isEmpty()) {
            binding.tvUnpaidCountBadge.setText("0 hóa đơn chờ TT");
        } else if (unpaidCount == 0) {
            binding.tvUnpaidCountBadge.setText("Đã thanh toán hết");
        } else {
            binding.tvUnpaidCountBadge.setText(unpaidCount + " hóa đơn chờ TT");
        }

        String updatedDesc = "Đã thanh toán: " + CurrencyUtils.formatVND(totalPaid)
                + " | Tổng tích lũy: " + CurrencyUtils.formatVND(totalAll)
                + "\nTra cứu hóa đơn viện phí chưa thanh toán và thanh toán qua VietQR hoặc Tiền mặt.";
        binding.tvModuleDescription.setText(updatedDesc);
        InfoHintHelper.attach(
                binding.btnInfoMedical,
                updatedDesc,
                "ADMIN".equalsIgnoreCase(sessionManager.getRole()),
                true
        );

        if (unpaidHistories.isEmpty()) {
            binding.tvEmptyState.setVisibility(View.VISIBLE);
            binding.rvMedicalHistories.setVisibility(View.GONE);
        } else {
            binding.tvEmptyState.setVisibility(View.GONE);
            binding.rvMedicalHistories.setVisibility(View.VISIBLE);
            adapter.updateData(unpaidHistories);
        }
    }

    @Override
    public void onPay(MedicalHistory history) {
        showPaymentStrategyDialog(history);
    }

    private void showPaymentStrategyDialog(MedicalHistory history) {
        if (!isAdded()) return;
        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_payment_method, null, false);

        TextView tvSubtitle = dialogView.findViewById(R.id.tvPaymentMethodSubtitle);
        TextView tvAmount = dialogView.findViewById(R.id.tvPaymentMethodAmount);
        View cardVietQr = dialogView.findViewById(R.id.cardOptionVietQr);
        View cardCash = dialogView.findViewById(R.id.cardOptionCash);
        View btnClose = dialogView.findViewById(R.id.btnPaymentMethodClose);

        String petLabel = (history.getPetName() != null && !history.getPetName().trim().isEmpty())
                ? history.getPetName().trim()
                : ("Thú cưng #" + history.getPetId());
        tvSubtitle.setText("Hóa đơn #" + history.getId() + " • " + petLabel);
        tvAmount.setText(CurrencyUtils.formatVND(history.getCost()));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        cardVietQr.setOnClickListener(v -> {
            dialog.dismiss();
            paymentContext.setStrategy(new VietQrPaymentStrategy());
            showPaymentPreviewAndConfirmDialog(history);
        });
        cardCash.setOnClickListener(v -> {
            dialog.dismiss();
            paymentContext.setStrategy(new CashPaymentStrategy());
            showPaymentPreviewAndConfirmDialog(history);
        });
        btnClose.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    private void showPaymentPreviewAndConfirmDialog(MedicalHistory history) {
        if (!isAdded()) return;
        PaymentStrategy currentStrategy = paymentContext.getStrategy();
        View previewView = currentStrategy.buildPreviewView(this, history);

        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_payment_confirm, null, false);
        TextView tvTitle = dialogView.findViewById(R.id.tvPaymentConfirmTitle);
        FrameLayout previewContainer = dialogView.findViewById(R.id.containerPaymentPreview);
        View btnSubmit = dialogView.findViewById(R.id.btnPaymentConfirmSubmit);
        View btnBack = dialogView.findViewById(R.id.btnPaymentConfirmBack);

        tvTitle.setText(currentStrategy.getDisplayName());
        previewContainer.removeAllViews();
        previewContainer.addView(previewView);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        btnSubmit.setOnClickListener(v -> {
            dialog.dismiss();
            String resultMsg = paymentContext.processPayment(requireContext(), history);
            MedicalHistoryRepository.getInstance().payMedicalHistory(history.getId(), history.getPaymentMethod());
            updateUiState();
            Toast.makeText(getContext(), resultMsg, Toast.LENGTH_LONG).show();

            appointmentApi.payMedicalHistory(history.getId(), history.getPaymentMethod()).enqueue(new Callback<MedicalHistory>() {
                @Override
                public void onResponse(@NonNull Call<MedicalHistory> call, @NonNull Response<MedicalHistory> response) {
                    if (isAdded() && binding != null) {
                        loadMedicalHistoriesAndStats();
                    }
                }

                @Override
                public void onFailure(@NonNull Call<MedicalHistory> call, @NonNull Throwable t) {
                    if (isAdded() && binding != null) {
                        updateUiState();
                    }
                }
            });
        });

        btnBack.setOnClickListener(v -> {
            dialog.dismiss();
            showPaymentStrategyDialog(history);
        });

        dialog.show();
    }
}
