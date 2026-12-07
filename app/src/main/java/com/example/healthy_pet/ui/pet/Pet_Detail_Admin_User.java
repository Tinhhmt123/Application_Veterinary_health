package com.example.healthy_pet.ui.pet;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.healthy_pet.R;
import com.example.healthy_pet.api.RetrofitClient;
import com.example.healthy_pet.api.VaccinationApi;
import com.example.healthy_pet.models.Pet;
import com.example.healthy_pet.models.VaccinationRecord;
import com.example.healthy_pet.models.WeightLog;
import com.example.healthy_pet.ui.Page_Admin;
import com.example.healthy_pet.ui.Page_User;
import com.example.healthy_pet.ui.component.Pet_Form_Admin_User;
import com.example.healthy_pet.ui.component.Weight_Logs_Admin_User;
import com.example.healthy_pet.utils.FormErrorHelper;
import com.example.healthy_pet.utils.ImageMultipartUtils;
import com.example.healthy_pet.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class Pet_Detail_Admin_User extends Fragment {

    private static final String ARG_PET = "arg_pet";
    private static final String ARG_IS_ADMIN = "arg_is_admin";

    private Pet currentPet;
    private boolean isAdminMode;

    private Pet_Form_Admin_User petFormAdminUser;

    private View viewBanner;
    private ImageView ivAvatar;

    private TextView tvNameSpecies;
    private TextView tvBreedGender;
    private TextView tvBirthDate;
    private TextView tvOwner;
    private TextView tvCurrentWeight;
    private TextView tvWeightTrend;

    private MaterialButton btnBooking;

    // Nhật ký cân nặng
    private ProgressBar progressBarLogs;
    private TextView tvLogsEmpty;
    private LinearLayout layoutTimeline;

    // Sổ tiêm chủng
    private ProgressBar progressVaccinations;
    private TextView tvVaccinationsEmpty;
    private TextView tvVaccinationCount;
    private LinearLayout layoutVaccinations;
    private MaterialButton btnAddVaccination;

    private VaccinationApi vaccinationApi;
    private SessionManager sessionManager;

    private boolean isSavingVaccination = false;

    // USER chọn ảnh dấu mộc cho một hồ sơ tiêm đã tồn tại.
    private Long pendingStampUploadRecordId;

    private final ActivityResultLauncher<String> pickVaccinationStampLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.GetContent(),
                    uri -> {
                        Long recordId = pendingStampUploadRecordId;
                        pendingStampUploadRecordId = null;
                        if (uri != null && recordId != null) {
                            uploadVaccinationStamp(recordId, uri);
                        }
                    }
            );

    private final ActivityResultLauncher<String> pickPetAvatarLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.GetContent(),
                    uri -> {
                        if (petFormAdminUser != null) {
                            petFormAdminUser.onImagePicked(uri);
                        }
                    }
            );

    public static Pet_Detail_Admin_User newInstance(
            @NonNull Pet pet,
            boolean isAdminMode
    ) {
        Pet_Detail_Admin_User fragment = new Pet_Detail_Admin_User();

        Bundle args = new Bundle();
        args.putSerializable(ARG_PET, pet);
        args.putBoolean(ARG_IS_ADMIN, isAdminMode);

        fragment.setArguments(args);

        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {

        View view = inflater.inflate(
                R.layout.pet_detail_admin_user,
                container,
                false
        );

        if (getArguments() != null) {
            currentPet = (Pet) getArguments().getSerializable(ARG_PET);
            isAdminMode = getArguments().getBoolean(ARG_IS_ADMIN, false);
        }

        if (currentPet == null) {
            navigateBackToPetList();
            return view;
        }

        // =========================
        // ÁNH XẠ VIEW THÔNG TIN PET
        // =========================

        viewBanner = view.findViewById(R.id.viewDetailPetBanner);
        ivAvatar = view.findViewById(R.id.ivDetailPetAvatar);

        tvNameSpecies = view.findViewById(R.id.tvDetailPetNameSpecies);
        tvBreedGender = view.findViewById(R.id.tvDetailPetBreedGender);
        tvBirthDate = view.findViewById(R.id.tvDetailPetBirthDate);
        tvOwner = view.findViewById(R.id.tvDetailPetOwner);
        tvCurrentWeight = view.findViewById(R.id.tvDetailPetCurrentWeight);
        tvWeightTrend = view.findViewById(R.id.tvDetailWeightTrend);

        btnBooking = view.findViewById(R.id.btnDetailPetBooking);

        // =========================
        // ÁNH XẠ VIEW CÂN NẶNG
        // =========================

        progressBarLogs = view.findViewById(R.id.progressBarDetailLogs);
        tvLogsEmpty = view.findViewById(R.id.tvDetailLogsEmpty);
        layoutTimeline = view.findViewById(R.id.layoutDetailWeightTimeline);

        // =========================
        // ÁNH XẠ VIEW SỔ TIÊM
        // =========================

        progressVaccinations =
                view.findViewById(R.id.progressDetailVaccinations);

        tvVaccinationsEmpty =
                view.findViewById(R.id.tvDetailVaccinationsEmpty);

        tvVaccinationCount =
                view.findViewById(R.id.tvDetailVaccinationCount);

        layoutVaccinations =
                view.findViewById(R.id.layoutDetailVaccinations);

        btnAddVaccination =
                view.findViewById(R.id.btnDetailAddVaccination);

        sessionManager = new SessionManager(requireContext());
        vaccinationApi = RetrofitClient.getVaccinationApi();

        // Chỉ ADMIN mới thấy nút thêm
        btnAddVaccination.setVisibility(
                canManageVaccinations() ? View.VISIBLE : View.GONE
        );

        btnAddVaccination.setOnClickListener(
                v -> showVaccinationDialog(null)
        );

        // =========================
        // MÀU GIAO DIỆN THEO ROLE
        // =========================

        int bannerColor = ContextCompat.getColor(
                requireContext(),
                isAdminMode ? R.color.stitch_header_admin : R.color.stitch_primary_container
        );

        if (viewBanner != null) {
            viewBanner.setBackgroundColor(bannerColor);
        }

        if (btnBooking != null) {
            btnBooking.setBackgroundTintList(
                    ContextCompat.getColorStateList(requireContext(), R.color.stitch_primary_solid)
            );

            btnBooking.setOnClickListener(
                    v -> navigateToBookingPage()
            );
        }

        // =========================
        // FORM QUẢN LÝ THÚ CƯNG
        // =========================

        petFormAdminUser = new Pet_Form_Admin_User(
                this,
                isAdminMode,
                currentPet.getUserId(),
                pickPetAvatarLauncher,
                this::loadDetailAndLogs
        );

        view.findViewById(R.id.btnDetailPetEdit).setOnClickListener(
                v -> petFormAdminUser.showPetFormDialog(
                        currentPet,
                        this::loadDetailAndLogs
                )
        );

        view.findViewById(R.id.btnDetailPetWeight).setOnClickListener(
                v -> Weight_Logs_Admin_User.showWeightLogsDialog(
                        this,
                        currentPet,
                        this::loadDetailAndLogs
                )
        );

        view.findViewById(R.id.btnDetailPetDelete).setOnClickListener(
                v -> Pet_Form_Admin_User.confirmAndDeletePet(
                        this,
                        currentPet,
                        this::navigateBackToPetList
                )
        );

        // =========================
        // TẢI DỮ LIỆU
        // =========================

        bindPetHeader();
        loadDetailAndLogs();
        loadVaccinations();

        return view;
    }

    // =====================================================
    // PHÂN QUYỀN SỔ TIÊM CHỦNG
    // =====================================================

    private boolean canManageVaccinations() {
        return isAdded()
                && isAdminMode
                && sessionManager != null
                && "ADMIN".equalsIgnoreCase(sessionManager.getRole());
    }

    private boolean canUploadVaccinationStamp() {
        return isAdded()
                && !isAdminMode
                && sessionManager != null
                && "USER".equalsIgnoreCase(sessionManager.getRole());
    }

    // =====================================================
    // TẢI DANH SÁCH TIÊM CHỦNG
    // =====================================================

    private void loadVaccinations() {

        if (!isAdded()
                || currentPet == null
                || currentPet.getId() == null) {
            return;
        }

        progressVaccinations.setVisibility(View.VISIBLE);

        vaccinationApi.getVaccinationsByPet(
                currentPet.getId()
        ).enqueue(new Callback<List<VaccinationRecord>>() {

            @Override
            public void onResponse(
                    @NonNull Call<List<VaccinationRecord>> call,
                    @NonNull Response<List<VaccinationRecord>> response
            ) {

                if (!isAdded()) return;

                progressVaccinations.setVisibility(View.GONE);

                if (response.isSuccessful() && response.body() != null) {

                    renderVaccinations(response.body());

                } else {

                    Toast.makeText(
                            requireContext(),
                            "Không tải được sổ tiêm. Mã lỗi: " + response.code(),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<VaccinationRecord>> call,
                    @NonNull Throwable t
            ) {

                if (!isAdded()) return;

                progressVaccinations.setVisibility(View.GONE);

                Toast.makeText(
                        requireContext(),
                        "Lỗi tải sổ tiêm: " + t.getMessage(),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // =====================================================
    // HIỂN THỊ DANH SÁCH TIÊM CHỦNG
    // =====================================================

    private void renderVaccinations(List<VaccinationRecord> records) {

        if (!isAdded()) return;

        layoutVaccinations.removeAllViews();

        if (records == null || records.isEmpty()) {

            tvVaccinationsEmpty.setVisibility(View.VISIBLE);
            tvVaccinationCount.setText("0 mũi tiêm");

            return;
        }

        tvVaccinationsEmpty.setVisibility(View.GONE);

        tvVaccinationCount.setText(
                records.size() + " mũi tiêm"
        );

        for (VaccinationRecord record : records) {

            LinearLayout card = new LinearLayout(requireContext());

            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));

            GradientDrawable background = new GradientDrawable();

            background.setColor(
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.stitch_surface_low
                    )
            );
            background.setStroke(
                    dp(1),
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.stitch_outline_variant
                    )
            );

            background.setCornerRadius(dp(12));

            card.setBackground(background);

            LinearLayout.LayoutParams cardParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );

            cardParams.bottomMargin = dp(8);

            card.setLayoutParams(cardParams);

            // Tên vaccine
            TextView title = new TextView(requireContext());

            title.setText(
                    record.getVaccineName() == null
                            ? "Vaccine"
                            : record.getVaccineName()
            );

            title.setTextSize(14);
            title.setTypeface(null, Typeface.BOLD);

            title.setTextColor(
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.stitch_on_surface
                    )
            );

            card.addView(title);

            // Ngày tiêm và ngày hẹn
            TextView dates = new TextView(requireContext());

            String detail =
                    "Ngày tiêm: " + safe(record.getInjectionDate())
                            + "\nMũi tiếp theo: " + safe(record.getNextDueDate());

            if (!TextUtils.isEmpty(record.getClinicName())) {
                detail += "\nPhòng khám: " + record.getClinicName();
            }

            dates.setText(detail);
            dates.setTextSize(12);

            dates.setTextColor(
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.stitch_on_surface_variant
                    )
            );

            card.addView(dates);

            // Chỉ ADMIN có nút Sửa và Xóa
            if (canManageVaccinations()) {

                LinearLayout actions = new LinearLayout(requireContext());
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setGravity(Gravity.CENTER_VERTICAL);
                actions.setPadding(dp(4), 0, dp(4), 0);

                MaterialButton btnEdit =
                        createDetailVaccinationButton("Sửa");

                MaterialButton btnDelete =
                        createDetailVaccinationButton("Xóa");
                btnDelete.setBackgroundTintList(
                        ContextCompat.getColorStateList(requireContext(), R.color.stitch_error_solid)
                );

                // Hai nút chia đều chiều rộng, có khoảng cách thật 14dp.
                LinearLayout.LayoutParams editParams =
                        new LinearLayout.LayoutParams(
                                0,
                                dp(42),
                                1f
                        );

                LinearLayout.LayoutParams deleteParams =
                        new LinearLayout.LayoutParams(
                                0,
                                dp(42),
                                1f
                        );

                View gap = new View(requireContext());
                LinearLayout.LayoutParams gapParams =
                        new LinearLayout.LayoutParams(dp(14), 1);

                actions.addView(btnEdit, editParams);
                actions.addView(gap, gapParams);
                actions.addView(btnDelete, deleteParams);

                btnEdit.setOnClickListener(
                        v -> showVaccinationDialog(record)
                );

                btnDelete.setOnClickListener(
                        v -> confirmDeleteVaccination(record)
                );

                LinearLayout.LayoutParams actionsParams =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                actionsParams.topMargin = dp(10);

                card.addView(actions, actionsParams);
            } else if (canUploadVaccinationStamp()) {
                // USER chỉ được bổ sung/thay ảnh dấu mộc, không sửa dữ liệu tiêm.
                if (!TextUtils.isEmpty(record.getStampImageUrl())) {
                    TextView stampStatus = new TextView(requireContext());
                    stampStatus.setText("Đã có ảnh dấu mộc. Bạn có thể tải ảnh mới để thay thế.");
                    stampStatus.setTextSize(12);
                    stampStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.stitch_on_surface_variant));
                    LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    statusParams.topMargin = dp(8);
                    card.addView(stampStatus, statusParams);
                }

                MaterialButton btnUploadStamp = new MaterialButton(requireContext());
                btnUploadStamp.setText(TextUtils.isEmpty(record.getStampImageUrl())
                        ? "Tải ảnh dấu mộc"
                        : "Thay ảnh dấu mộc");
                btnUploadStamp.setAllCaps(false);
                btnUploadStamp.setTextSize(13);
                btnUploadStamp.setCornerRadius(dp(12));
                btnUploadStamp.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.stitch_primary_solid));
                btnUploadStamp.setTextColor(ContextCompat.getColor(requireContext(), R.color.stitch_on_primary_solid));
                btnUploadStamp.setInsetTop(0);
                btnUploadStamp.setInsetBottom(0);
                btnUploadStamp.setMinHeight(dp(40));
                btnUploadStamp.setMinimumHeight(dp(40));

                LinearLayout.LayoutParams uploadParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(42)
                );
                uploadParams.topMargin = dp(10);
                card.addView(btnUploadStamp, uploadParams);
                btnUploadStamp.setOnClickListener(v -> {
                    if (record.getId() == null) {
                        Toast.makeText(requireContext(), "Không xác định được hồ sơ tiêm.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pendingStampUploadRecordId = record.getId();
                    pickVaccinationStampLauncher.launch("image/*");
                });
            }

            layoutVaccinations.addView(card);
        }
    }

    // =====================================================
    // TẠO NÚT SỬA / XÓA TRONG CHI TIẾT THÚ CƯNG
    // =====================================================

    private MaterialButton createDetailVaccinationButton(String text) {

        MaterialButton button = new MaterialButton(requireContext());

        button.setText(text);
        button.setTextSize(13.5f);
        button.setTextColor(ContextCompat.getColor(requireContext(), R.color.stitch_on_primary_solid));
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setCornerRadius(dp(12));
        button.setBackgroundTintList(
                ContextCompat.getColorStateList(requireContext(), R.color.stitch_primary_solid)
        );

        // Tương thích với MaterialButton: chỉ dùng inset trên/dưới.
        button.setInsetTop(0);
        button.setInsetBottom(0);

        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(8), 0, dp(8), 0);

        return button;
    }

    // =====================================================
    // FORM THÊM / SỬA HỒ SƠ TIÊM
    // =====================================================

    private static final String[] COMMON_VACCINES = new String[]{
            "Vắc-xin 5 bệnh (Chó - DHPPi)",
            "Vắc-xin 7 bệnh (Chó - DHPPi + L)",
            "Vắc-xin phòng Dại (Rabies)",
            "Vắc-xin 4 bệnh (Mèo - FVRCP)",
            "Vắc-xin 3 bệnh (Mèo - FPV/FHV/FCV)",
            "Vắc-xin phòng nấm da",
            "Vắc-xin Lepto & Corona"
    };

    private void showVaccinationDialog(
            @Nullable VaccinationRecord editing
    ) {

        if (!canManageVaccinations()) {
            Toast.makeText(
                    requireContext(),
                    "Chỉ ADMIN được quản lý hồ sơ tiêm.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_vaccination_form, null);

        TextInputLayout tilVaccineName = dialogView.findViewById(R.id.tilVaccineName);
        AutoCompleteTextView actvVaccineName = dialogView.findViewById(R.id.actvVaccineName);
        TextInputLayout tilInjectionDate = dialogView.findViewById(R.id.tilInjectionDate);
        EditText edtInjectionDate = dialogView.findViewById(R.id.edtInjectionDate);
        TextInputLayout tilNextDueDate = dialogView.findViewById(R.id.tilNextDueDate);
        EditText edtNextDueDate = dialogView.findViewById(R.id.edtNextDueDate);
        EditText edtClinicName = dialogView.findViewById(R.id.edtClinicName);

        MaterialButton btnQuick5Days = dialogView.findViewById(R.id.btnQuickDue5Days);
        MaterialButton btnQuick1Month = dialogView.findViewById(R.id.btnQuickDue1Month);
        MaterialButton btnQuick1Year = dialogView.findViewById(R.id.btnQuickDue1Year);

        ArrayAdapter<String> vaccineAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                COMMON_VACCINES
        );
        actvVaccineName.setAdapter(vaccineAdapter);
        actvVaccineName.setOnClickListener(v -> actvVaccineName.showDropDown());

        FormErrorHelper.attachAutoClear(tilVaccineName, actvVaccineName);
        FormErrorHelper.attachAutoClear(tilInjectionDate, edtInjectionDate);
        FormErrorHelper.attachAutoClear(tilNextDueDate, edtNextDueDate);

        SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String todayStr = isoFormat.format(new Date());

        if (editing != null) {
            actvVaccineName.setText(editing.getVaccineName(), false);
            edtInjectionDate.setText(editing.getInjectionDate());
            edtNextDueDate.setText(editing.getNextDueDate());
            edtClinicName.setText(editing.getClinicName());
        } else {
            edtInjectionDate.setText(todayStr);
            Calendar defaultDue = Calendar.getInstance();
            defaultDue.add(Calendar.MONTH, 1);
            edtNextDueDate.setText(isoFormat.format(defaultDue.getTime()));
        }

        // Mở DatePicker cho Ngày tiêm (không cho chọn tương lai)
        View.OnClickListener openInjectionPicker = v -> {
            if (!isAdded()) return;
            Calendar cal = parseIsoCalendar(edtInjectionDate.getText().toString().trim());
            DatePickerDialog picker = new DatePickerDialog(
                    requireContext(),
                    (view, year, month, dayOfMonth) -> {
                        String picked = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                        edtInjectionDate.setText(picked);
                        FormErrorHelper.clearError(tilInjectionDate);
                        String currentDue = edtNextDueDate.getText().toString().trim();
                        if (!isValidDate(currentDue) || currentDue.compareTo(picked) <= 0) {
                            Calendar nextCal = parseIsoCalendar(picked);
                            nextCal.add(Calendar.DAY_OF_MONTH, 30);
                            edtNextDueDate.setText(isoFormat.format(nextCal.getTime()));
                            FormErrorHelper.clearError(tilNextDueDate);
                        }
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
            );
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        };
        edtInjectionDate.setOnClickListener(openInjectionPicker);
        tilInjectionDate.setStartIconOnClickListener(openInjectionPicker);

        // Mở DatePicker cho Ngày tiêm tiếp theo (bắt buộc > ngày tiêm)
        View.OnClickListener openNextDuePicker = v -> {
            if (!isAdded()) return;
            String injText = edtInjectionDate.getText().toString().trim();
            Calendar minCal = parseIsoCalendar(isValidDate(injText) ? injText : todayStr);
            minCal.set(Calendar.HOUR_OF_DAY, 0);
            minCal.set(Calendar.MINUTE, 0);
            minCal.set(Calendar.SECOND, 0);
            minCal.set(Calendar.MILLISECOND, 0);
            minCal.add(Calendar.DAY_OF_MONTH, 1);

            Calendar cal = parseIsoCalendar(edtNextDueDate.getText().toString().trim());
            if (cal.getTimeInMillis() < minCal.getTimeInMillis()) {
                cal.setTimeInMillis(minCal.getTimeInMillis());
            }

            DatePickerDialog picker = new DatePickerDialog(
                    requireContext(),
                    (view, year, month, dayOfMonth) -> {
                        String picked = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                        edtNextDueDate.setText(picked);
                        FormErrorHelper.clearError(tilNextDueDate);
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
            );
            picker.getDatePicker().setMinDate(minCal.getTimeInMillis());
            picker.show();
        };
        edtNextDueDate.setOnClickListener(openNextDuePicker);
        tilNextDueDate.setStartIconOnClickListener(openNextDuePicker);

        btnQuick5Days.setOnClickListener(v -> applyRelativeDueDate(edtInjectionDate, edtNextDueDate, tilNextDueDate, Calendar.DAY_OF_MONTH, 5));
        btnQuick1Month.setOnClickListener(v -> applyRelativeDueDate(edtInjectionDate, edtNextDueDate, tilNextDueDate, Calendar.MONTH, 1));
        btnQuick1Year.setOnClickListener(v -> applyRelativeDueDate(edtInjectionDate, edtNextDueDate, tilNextDueDate, Calendar.YEAR, 1));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(editing == null ? "Thêm hồ sơ tiêm" : "Sửa hồ sơ tiêm")
                .setView(dialogView)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", null)
                .create();

        dialog.setOnShowListener(d ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(v -> {
                            FormErrorHelper.clearAll(tilVaccineName, tilInjectionDate, tilNextDueDate);

                            String name = actvVaccineName.getText().toString().trim();
                            String date = edtInjectionDate.getText().toString().trim();
                            String next = edtNextDueDate.getText().toString().trim();
                            String clinicName = edtClinicName.getText().toString().trim();

                            boolean hasError = false;
                            if (name.isEmpty()) {
                                FormErrorHelper.showError(tilVaccineName, actvVaccineName, "Vui lòng chọn hoặc nhập tên vắc-xin");
                                hasError = true;
                            }
                            if (!isValidDate(date)) {
                                FormErrorHelper.showError(tilInjectionDate, edtInjectionDate, "Vui lòng chọn ngày tiêm hợp lệ");
                                hasError = true;
                            } else {
                                String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                                if (date.compareTo(today) > 0) {
                                    FormErrorHelper.showError(tilInjectionDate, edtInjectionDate, "Ngày tiêm không được lớn hơn hôm nay");
                                    hasError = true;
                                }
                            }
                            if (!isValidDate(next)) {
                                FormErrorHelper.showError(tilNextDueDate, edtNextDueDate, "Vui lòng chọn ngày tiêm tiếp theo");
                                hasError = true;
                            } else if (isValidDate(date) && next.compareTo(date) <= 0) {
                                FormErrorHelper.showError(tilNextDueDate, edtNextDueDate, "Ngày tiêm tiếp theo phải sau ngày tiêm");
                                hasError = true;
                            }

                            if (hasError) return;

                            saveVaccination(
                                    editing,
                                    name,
                                    date,
                                    next,
                                    clinicName,
                                    dialog
                            );
                        })
        );

        dialog.show();
    }

    private Calendar parseIsoCalendar(String dateStr) {
        Calendar cal = Calendar.getInstance();
        if (isValidDate(dateStr)) {
            try {
                Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr);
                if (parsed != null) {
                    cal.setTime(parsed);
                }
            } catch (Exception ignored) {
            }
        }
        return cal;
    }

    private void applyRelativeDueDate(EditText edtInjection, EditText edtDue, TextInputLayout tilDue, int field, int amount) {
        String baseStr = edtInjection.getText().toString().trim();
        Calendar cal = parseIsoCalendar(baseStr);
        cal.add(field, amount);
        String formatted = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
        edtDue.setText(formatted);
        FormErrorHelper.clearError(tilDue);
    }

    // =====================================================
    // LƯU HỒ SƠ TIÊM
    // =====================================================

    private void saveVaccination(
            @Nullable VaccinationRecord editing,
            String name,
            String date,
            String next,
            String clinic,
            AlertDialog dialog
    ) {

        if (isSavingVaccination || !canManageVaccinations()) return;

        if (currentPet == null || currentPet.getId() == null) {
            Toast.makeText(requireContext(), "Không xác định được thú cưng.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (sessionManager != null && !TextUtils.isEmpty(sessionManager.getAccessToken())) {
            RetrofitClient.setAccessToken(sessionManager.getAccessToken());
        }

        isSavingVaccination = true;
        if (btnAddVaccination != null) btnAddVaccination.setEnabled(false);

        RequestBody petId = createPart(String.valueOf(currentPet.getId()));
        RequestBody vaccineName = createPart(name);
        RequestBody injectionDate = createPart(date);
        RequestBody nextDueDate = createPart(next);
        RequestBody clinicName = createPart(clinic);

        Call<VaccinationRecord> call;
        if (editing == null) {
            call = vaccinationApi.createVaccination(
                    petId, vaccineName, injectionDate, nextDueDate, clinicName, null
            );
        } else {
            call = vaccinationApi.updateVaccination(
                    editing.getId(), petId, vaccineName, injectionDate,
                    nextDueDate, clinicName, null
            );
        }

        call.enqueue(new Callback<VaccinationRecord>() {
            @Override
            public void onResponse(
                    @NonNull Call<VaccinationRecord> call,
                    @NonNull Response<VaccinationRecord> response
            ) {
                if (!isAdded()) return;

                isSavingVaccination = false;
                if (btnAddVaccination != null) btnAddVaccination.setEnabled(true);

                if (response.isSuccessful()) {
                    dialog.dismiss();
                    loadVaccinations();
                    Toast.makeText(requireContext(), "Lưu hồ sơ tiêm thành công.", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(
                            requireContext(),
                            extractErrorDetail(response, "Lưu hồ sơ thất bại"),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<VaccinationRecord> call,
                    @NonNull Throwable t
            ) {
                if (!isAdded()) return;

                isSavingVaccination = false;
                if (btnAddVaccination != null) btnAddVaccination.setEnabled(true);
                Toast.makeText(
                        requireContext(),
                        "Lỗi lưu hồ sơ: " + t.getMessage(),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    private String extractErrorDetail(Response<?> response, String prefix) {
        String detail = "";
        try {
            if (response.errorBody() != null) {
                String raw = response.errorBody().string();
                if (!TextUtils.isEmpty(raw)) {
                    JSONObject obj = new JSONObject(raw);
                    if (obj.has("message") && !obj.isNull("message")) {
                        detail = obj.optString("message");
                    } else if (obj.has("detail") && !obj.isNull("detail")) {
                        detail = obj.optString("detail");
                    } else if (obj.has("error") && !obj.isNull("error")) {
                        detail = obj.optString("error");
                    } else {
                        detail = raw;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (response.code() == 401 && TextUtils.isEmpty(detail)) {
            detail = "Phiên đăng nhập đã hết hạn, vui lòng đăng xuất và đăng nhập lại.";
        }
        return TextUtils.isEmpty(detail)
                ? prefix + " (Mã lỗi: " + response.code() + ")"
                : prefix + ": " + detail;
    }

    // USER chỉ cập nhật ảnh dấu mộc của hồ sơ thuộc thú cưng chính mình.
    private void uploadVaccinationStamp(Long recordId, Uri imageUri) {
        if (!isAdded()) return;
        if (!canUploadVaccinationStamp() || recordId == null || imageUri == null) {
            Toast.makeText(requireContext(), "Bạn không có quyền tải ảnh dấu mộc.", Toast.LENGTH_SHORT).show();
            return;
        }

        final MultipartBody.Part imagePart;
        try {
            imagePart = createStampImagePart(imageUri);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Không thể đọc ảnh: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        vaccinationApi.uploadVaccinationStamp(recordId, imagePart)
                .enqueue(new Callback<VaccinationRecord>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<VaccinationRecord> call,
                            @NonNull Response<VaccinationRecord> response
                    ) {
                        if (!isAdded()) return;
                        if (response.isSuccessful()) {
                            Toast.makeText(requireContext(), "Tải ảnh dấu mộc thành công.", Toast.LENGTH_SHORT).show();
                            loadVaccinations();
                        } else {
                            Toast.makeText(requireContext(), "Tải ảnh thất bại. Mã lỗi: " + response.code(), Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<VaccinationRecord> call,
                            @NonNull Throwable t
                    ) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), "Lỗi tải ảnh: " + t.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    // Đọc ảnh từ URI và đóng gói thành multipart có tên part stampImage
    private MultipartBody.Part createStampImagePart(Uri imageUri) throws Exception {
        String mimeType = requireContext().getContentResolver().getType(imageUri);
        if (mimeType == null || !mimeType.startsWith("image/")) {
            throw new IllegalArgumentException("Tệp được chọn không phải hình ảnh.");
        }

        byte[] imageBytes;
        try (InputStream input = requireContext().getContentResolver().openInputStream(imageUri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            if (input == null) throw new IllegalArgumentException("Không mở được ảnh.");

            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
                if (output.size() > 10 * 1024 * 1024) {
                    throw new IllegalArgumentException("Ảnh không được vượt quá 10 MB.");
                }
            }
            imageBytes = output.toByteArray();
        }

        if (imageBytes.length == 0) throw new IllegalArgumentException("Ảnh rỗng.");

        RequestBody body = RequestBody.create(MediaType.parse(mimeType), imageBytes);
        String extension = "jpg";
        if ("image/png".equalsIgnoreCase(mimeType)) extension = "png";
        else if ("image/webp".equalsIgnoreCase(mimeType)) extension = "webp";
        else if ("image/jpeg".equalsIgnoreCase(mimeType)) extension = "jpg";

        return MultipartBody.Part.createFormData(
                "stampImage",
                "vaccination_stamp." + extension,
                body
        );
    }

    // =====================================================
    // XÓA HỒ SƠ TIÊM
    // =====================================================

    private void confirmDeleteVaccination(
            VaccinationRecord record
    ) {

        if (!canManageVaccinations()) return;

        new AlertDialog.Builder(requireContext())
                .setTitle("Xóa hồ sơ tiêm chủng?")
                .setMessage("Bạn có chắc muốn xóa hồ sơ tiêm này?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (dialog, which) ->
                        deleteVaccination(record)
                )
                .show();
    }

    private void deleteVaccination(VaccinationRecord record) {

        if (!canManageVaccinations()
                || record == null
                || record.getId() == null) {
            return;
        }

        vaccinationApi.deleteVaccination(
                record.getId()
        ).enqueue(new Callback<Void>() {

            @Override
            public void onResponse(
                    @NonNull Call<Void> call,
                    @NonNull Response<Void> response
            ) {

                if (!isAdded()) return;

                if (response.isSuccessful()) {

                    loadVaccinations();

                    Toast.makeText(
                            requireContext(),
                            "Đã xóa hồ sơ tiêm.",
                            Toast.LENGTH_SHORT
                    ).show();

                } else {

                    Toast.makeText(
                            requireContext(),
                            "Xóa thất bại. Mã lỗi: " + response.code(),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<Void> call,
                    @NonNull Throwable t
            ) {

                if (!isAdded()) return;

                Toast.makeText(
                        requireContext(),
                        "Lỗi xóa hồ sơ: " + t.getMessage(),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // =====================================================
    // HÀM HỖ TRỢ SỔ TIÊM
    // =====================================================

    private EditText createInput(String hint) {

        EditText editText = new EditText(requireContext());

        editText.setSingleLine(true);
        editText.setHint(hint);

        return editText;
    }

    private RequestBody createPart(String value) {

        return RequestBody.create(
                MediaType.parse("text/plain; charset=utf-8"),
                value == null ? "" : value
        );
    }

    private boolean isValidDate(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return false;
        }
        try {

            SimpleDateFormat format =
                    new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            format.setLenient(false);

            Date parsed = format.parse(value);

            return parsed != null;

        } catch (Exception e) {

            return false;
        }
    }

    private String safe(String value) {

        if (value == null || value.trim().isEmpty()) {
            return "Chưa cập nhật";
        }

        return value;
    }

    private int dp(float value) {

        return (int) (
                value * getResources().getDisplayMetrics().density + 0.5f
        );
    }

    // =====================================================
    // HIỂN THỊ THÔNG TIN THÚ CƯNG
    // =====================================================

    private void bindPetHeader() {

        if (!isAdded() || currentPet == null) return;

        Context context = requireContext();

        String species =
                currentPet.getSpecies() != null
                        && !currentPet.getSpecies().isEmpty()
                        ? currentPet.getSpecies()
                        : "Thú cưng";

        tvNameSpecies.setText(
                (currentPet.getName() != null
                        ? currentPet.getName()
                        : "Chưa đặt tên")
                        + " (" + species + ")"
        );

        String breed =
                currentPet.getBreed() != null
                        && !currentPet.getBreed().trim().isEmpty()
                        ? currentPet.getBreed().trim()
                        : "Chưa rõ giống";

        String gender =
                currentPet.getGender() != null
                        && !currentPet.getGender().trim().isEmpty()
                        ? currentPet.getGender().trim()
                        : "Chưa rõ";

        tvBreedGender.setText(
                "Giống: " + breed + " • " + gender
        );

        String birth =
                currentPet.getBirthDate() != null
                        && !currentPet.getBirthDate().trim().isEmpty()
                        ? currentPet.getBirthDate().trim()
                        : "Chưa cập nhật";

        tvBirthDate.setText("Ngày sinh: " + birth);

        double weight =
                currentPet.getCurrentWeight() != null
                        ? currentPet.getCurrentWeight()
                        : 0.0;

        tvCurrentWeight.setText(
                String.format(Locale.US, "%.1f kg", weight)
        );

        if (isAdminMode) {

            String ownerName =
                    currentPet.getOwnerName() != null
                            && !currentPet.getOwnerName().trim().isEmpty()
                            ? currentPet.getOwnerName().trim()
                            : "Khách #" + currentPet.getUserId();

            String ownerPhone =
                    currentPet.getOwnerPhone() != null
                            && !currentPet.getOwnerPhone().trim().isEmpty()
                            ? " • " + currentPet.getOwnerPhone().trim()
                            : "";

            tvOwner.setText(
                    "Chủ nuôi: " + ownerName + ownerPhone
            );

            tvOwner.setVisibility(View.VISIBLE);

        } else {

            tvOwner.setVisibility(View.GONE);
        }

        if (currentPet.getAvatarUrl() != null
                && !currentPet.getAvatarUrl().isEmpty()) {

            ImageMultipartUtils.loadCircularAvatar(
                    context,
                    currentPet.getAvatarUrl(),
                    ivAvatar
            );

        } else {

            ivAvatar.setImageResource(R.mipmap.ic_launcher_round);
        }
    }

    // =====================================================
    // TẢI THÔNG TIN VÀ NHẬT KÝ CÂN NẶNG
    // =====================================================

    private void loadDetailAndLogs() {

        if (currentPet == null || currentPet.getId() == null) {
            return;
        }

        Long petId = currentPet.getId();

        progressBarLogs.setVisibility(View.VISIBLE);

        RetrofitClient.getPetWeightApi()
                .getPetById(petId)
                .enqueue(new Callback<Pet>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<Pet> call,
                            @NonNull Response<Pet> response
                    ) {

                        if (!isAdded()
                                || !response.isSuccessful()
                                || response.body() == null) {
                            return;
                        }

                        currentPet = response.body();

                        bindPetHeader();
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<Pet> call,
                            @NonNull Throwable t
                    ) {
                        // Không làm gián đoạn màn hình chi tiết
                    }
                });

        RetrofitClient.getPetWeightApi()
                .getWeightLogsByPet(petId)
                .enqueue(new Callback<List<WeightLog>>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<List<WeightLog>> call,
                            @NonNull Response<List<WeightLog>> response
                    ) {

                        if (!isAdded()) return;

                        progressBarLogs.setVisibility(View.GONE);

                        if (response.isSuccessful()
                                && response.body() != null) {

                            renderTimelineRows(response.body());
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<List<WeightLog>> call,
                            @NonNull Throwable t
                    ) {

                        if (!isAdded()) return;

                        progressBarLogs.setVisibility(View.GONE);
                    }
                });
    }

    // =====================================================
    // HIỂN THỊ TIMELINE CÂN NẶNG
    // =====================================================

    private void renderTimelineRows(List<WeightLog> logs) {

        if (!isAdded()) return;

        Context context = requireContext();

        layoutTimeline.removeAllViews();

        if (logs == null || logs.isEmpty()) {

            tvLogsEmpty.setVisibility(View.VISIBLE);

            if (tvWeightTrend != null) {
                tvWeightTrend.setVisibility(View.GONE);
            }

            return;
        }

        tvLogsEmpty.setVisibility(View.GONE);

        updateWeightTrendSummary(context, logs);

        float density =
                context.getResources().getDisplayMetrics().density;

        int pad = Math.round(10 * density);
        int marginBottom = Math.round(8 * density);

        for (int i = 0; i < logs.size(); i++) {

            WeightLog log = logs.get(i);

            boolean isLatest = (i == 0);

            LinearLayout row = new LinearLayout(context);

            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(pad, pad, pad, pad);

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    );

            params.bottomMargin =
                    (i == logs.size() - 1) ? 0 : marginBottom;

            row.setLayoutParams(params);

            GradientDrawable bg = new GradientDrawable();

            bg.setCornerRadius(12 * density);

            if (isLatest) {

                bg.setColor(
                        ContextCompat.getColor(
                                context,
                                R.color.stitch_secondary_container
                        )
                );

                bg.setStroke(
                        Math.round(1 * density),
                        ContextCompat.getColor(
                                context,
                                R.color.stitch_primary
                        )
                );

            } else {

                bg.setColor(
                        ContextCompat.getColor(
                                context,
                                R.color.stitch_surface_low
                        )
                );
                bg.setStroke(
                        Math.round(1 * density),
                        ContextCompat.getColor(
                                context,
                                R.color.stitch_outline_variant
                        )
                );
            }

            row.setBackground(bg);

            LinearLayout leftCol = new LinearLayout(context);

            leftCol.setOrientation(LinearLayout.VERTICAL);

            leftCol.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                    )
            );

            TextView tvDate = new TextView(context);

            String dateStr =
                    log.getRecordDate() != null
                            ? log.getRecordDate()
                            : "";

            tvDate.setText(
                    isLatest
                            ? dateStr + "  (Mới nhất)"
                            : dateStr
            );

            tvDate.setTextSize(12);
            tvDate.setTypeface(null, Typeface.BOLD);

            tvDate.setTextColor(
                    ContextCompat.getColor(
                            context,
                            isLatest
                                    ? R.color.stitch_on_secondary_container
                                    : R.color.stitch_on_surface
                    )
            );

            leftCol.addView(tvDate);

            if (log.getNote() != null
                    && !log.getNote().trim().isEmpty()) {

                TextView tvNote = new TextView(context);

                tvNote.setText(log.getNote().trim());
                tvNote.setTextSize(12);

                tvNote.setTextColor(
                        ContextCompat.getColor(
                                context,
                                R.color.stitch_on_surface_variant
                        )
                );

                leftCol.addView(tvNote);
            }

            TextView tvWeight = new TextView(context);

            double weight =
                    log.getWeight() != null
                            ? log.getWeight()
                            : 0.0;

            tvWeight.setText(
                    String.format(Locale.US, "%.1f kg", weight)
            );

            tvWeight.setTextSize(14);
            tvWeight.setTypeface(null, Typeface.BOLD);

            tvWeight.setTextColor(
                    ContextCompat.getColor(
                            context,
                            isLatest
                                    ? R.color.stitch_on_secondary_container
                                    : R.color.stitch_primary
                    )
            );

            row.addView(leftCol);
            row.addView(tvWeight);

            layoutTimeline.addView(row);
        }
    }

    // =====================================================
    // TÓM TẮT XU HƯỚNG CÂN NẶNG
    // =====================================================

    private void updateWeightTrendSummary(
            Context context,
            List<WeightLog> logs
    ) {

        if (tvWeightTrend == null
                || logs == null
                || logs.isEmpty()) {
            return;
        }

        double latest =
                logs.get(0).getWeight() != null
                        ? logs.get(0).getWeight()
                        : 0.0;

        double earliest =
                logs.get(logs.size() - 1).getWeight() != null
                        ? logs.get(logs.size() - 1).getWeight()
                        : 0.0;

        double diff = latest - earliest;

        tvWeightTrend.setVisibility(View.VISIBLE);

        if (logs.size() == 1) {

            tvWeightTrend.setText(
                    String.format(
                            Locale.US,
                            "1 mốc cân: %.1f kg",
                            latest
                    )
            );

            tvWeightTrend.setBackgroundResource(
                    R.drawable.bg_badge_slate
            );

            tvWeightTrend.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.stitch_on_surface_variant
                    )
            );

        } else if (diff > 0.05) {

            tvWeightTrend.setText(
                    String.format(
                            Locale.US,
                            "+%.1f kg so với lần đầu • %d mốc cân",
                            diff,
                            logs.size()
                    )
            );

            tvWeightTrend.setBackgroundResource(
                    R.drawable.bg_stitch_pill_secondary
            );

            tvWeightTrend.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.stitch_on_secondary_container
                    )
            );

        } else if (diff < -0.05) {

            tvWeightTrend.setText(
                    String.format(
                            Locale.US,
                            "%.1f kg so với lần đầu • %d mốc cân",
                            diff,
                            logs.size()
                    )
            );

            tvWeightTrend.setBackgroundResource(
                    R.drawable.bg_stitch_pill_error
            );

            tvWeightTrend.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.stitch_on_error_container
                    )
            );

        } else {

            tvWeightTrend.setText(
                    String.format(
                            Locale.US,
                            "Ổn định %.1f kg • %d mốc cân",
                            latest,
                            logs.size()
                    )
            );

            tvWeightTrend.setBackgroundResource(
                    R.drawable.bg_stitch_pill_secondary
            );

            tvWeightTrend.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.stitch_on_secondary_container
                    )
            );
        }
    }

    // =====================================================
    // ĐIỀU HƯỚNG
    // =====================================================

    private void navigateBackToPetList() {

        if (!isAdded()) return;

        Fragment parent = getParentFragment();

        if (parent != null
                && parent.getChildFragmentManager()
                .getBackStackEntryCount() > 0) {

            parent.getChildFragmentManager().popBackStack();
        }
    }

    private void navigateToBookingPage() {

        if (!isAdded()) return;

        Fragment parent = getParentFragment();

        if (parent instanceof Page_User) {

            ((Page_User) parent).navigateToBooking();

        } else if (parent instanceof Page_Admin) {

            ((Page_Admin) parent).navigateToAppointment();
        }
    }
}