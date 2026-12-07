package com.example.healthy_pet.ui.vaccine;
import android.app.AlertDialog;
import android.util.Log;
import android.app.DatePickerDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import androidx.core.content.ContextCompat;
import com.example.healthy_pet.R;
import com.example.healthy_pet.api.PetWeightApi;
import com.example.healthy_pet.api.RetrofitClient;
import com.example.healthy_pet.api.VaccinationApi;
import com.example.healthy_pet.models.Pet;
import com.example.healthy_pet.models.VaccinationRecord;
import com.example.healthy_pet.ui.Page_User;
import com.example.healthy_pet.utils.FormErrorHelper;
import com.example.healthy_pet.utils.InfoHintHelper;
import com.example.healthy_pet.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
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
import com.bumptech.glide.Glide;

public class VaccineAlertFragment extends Fragment {

    private static final String ARG_HISTORY_ONLY = "history_only";
    private boolean historyOnly = false;

    private Spinner spinnerPets;

    private TextView tvTotalVaccinations;
    private TextView tvUpcomingVaccinations;
    private TextView tvAlertEmpty;
    private TextView tvHistoryEmpty;
    private TextView tvError;

    private LinearLayout layoutAlerts;
    private LinearLayout layoutVaccinationHistory;

    private Button btnAddVaccination;
    private Button btnVaccinationNotifications;
    private ProgressBar progressBar;

    // Danh sách cảnh báo được lưu để hiển thị trong hộp thoại khi bấm chuông.
    private final List<VaccinationRecord> currentHealthAlerts = new ArrayList<>();

    private PetWeightApi petWeightApi;
    private VaccinationApi vaccinationApi;

    private SessionManager sessionManager;

    private Long userId;
    private Long selectedPetId;

    private final List<Pet> petList = new ArrayList<>();

    private Call<List<Pet>> petsCall;
    private Call<List<VaccinationRecord>> historyCall;
    private Call<List<VaccinationRecord>> alertsCall;
    private Call<VaccinationRecord> createCall;

    private boolean isCreatingVaccination = false;

    // Chỉ USER sử dụng launcher này để tải ảnh dấu mộc cho hồ sơ đã tồn tại.
    private ActivityResultLauncher<String> stampUploadLauncher;
    private Long pendingStampRecordId;

    /** Hiển thị ảnh dấu mộc đã được lưu trong hồ sơ tiêm chủng. */
    private void addStampImage(LinearLayout parent, String imageUrl) {
        if (parent == null || !isAdded()) {
            return;
        }

        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            Log.w("VACCINE_IMAGE", "Không có URL ảnh dấu mộc.");
            return;
        }

        String url = imageUrl.trim();

        // Ghép URL tương đối với địa chỉ máy chủ Backend.
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            String serverRoot = RetrofitClient.BASE_URL
                    .replaceFirst("/api/?$", "")
                    .replaceAll("/$", "");

            if (!url.startsWith("/")) {
                url = "/" + url;
            }

            url = serverRoot + url;
        }

        Log.d("VACCINE_IMAGE", "URL ảnh cuối cùng: " + url);

        ImageView imageView = new ImageView(requireContext());

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(180)
        );

        params.setMargins(
                dpToPx(10), dpToPx(8),
                dpToPx(10), dpToPx(16)
        );

        imageView.setLayoutParams(params);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setBackgroundColor(Color.WHITE);

        parent.addView(imageView);

        Glide.with(this)
                .load(url)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_menu_report_image)
                .into(imageView);
    }

    public VaccineAlertFragment() {
    }

    /** Tạo màn hình chỉ hiển thị lịch sử tiêm chủng, mở từ menu trượt. */
    public static VaccineAlertFragment newHistoryInstance() {
        VaccineAlertFragment fragment = new VaccineAlertFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_HISTORY_ONLY, true);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        stampUploadLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    Long recordId = pendingStampRecordId;
                    pendingStampRecordId = null;

                    if (uri != null && recordId != null) {
                        uploadStampForUser(recordId, uri);
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_vaccine_alert,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        historyOnly = getArguments() != null
                && getArguments().getBoolean(ARG_HISTORY_ONLY, false);

        sessionManager = new SessionManager(requireContext());

        initViews(view);
        View btnInfoVaccine = view.findViewById(R.id.btnInfoVaccine);
        View btnInfoVaccineHeader = view.findViewById(R.id.btnInfoVaccineHeader);
        TextView tvVaccinePageDesc = view.findViewById(R.id.tvVaccinePageDesc);
        CharSequence vaccineHint = historyOnly
                ? "Tra cứu toàn bộ lịch sử các mũi tiêm chủng và ảnh dấu mộc xác nhận của thú cưng."
                : (tvVaccinePageDesc != null ? tvVaccinePageDesc.getText() : "Theo dõi lịch tiêm định kỳ và cảnh báo sức khỏe thú cưng.");

        if (historyOnly) {
            configureHistoryOnlyScreen(view);
            InfoHintHelper.attach(btnInfoVaccineHeader, vaccineHint, isAdmin(), true);
        } else {
            configureMainVaccineScreen(view);
            InfoHintHelper.attach(btnInfoVaccine, vaccineHint, isAdmin(), false);
        }

        petWeightApi = RetrofitClient.getPetWeightApi();
        vaccinationApi = RetrofitClient.getVaccinationApi();

        userId = sessionManager.getUserId();

        // USER chỉ được xem sổ tiêm; ADMIN mới được thao tác thêm hồ sơ.
        btnAddVaccination.setVisibility(isAdmin() ? View.VISIBLE : View.GONE);
        btnAddVaccination.setEnabled(false);

        btnAddVaccination.setOnClickListener(v -> {
            if (!"ADMIN".equalsIgnoreCase(sessionManager.getRole())) {
                showToast("Tài khoản USER chỉ có quyền xem sổ tiêm chủng.");
                return;
            }

            if (userId == null || selectedPetId == null) {
                showToast("Vui lòng chọn thú cưng trước!");
                return;
            }

            showAddVaccinationDialog();
        });

        if (userId == null || userId <= 0) {

            showError(
                    "Không tìm thấy thông tin người dùng. Vui lòng đăng nhập lại."
            );

            return;
        }

        loadPets();
    }

    private void initViews(View view) {

        spinnerPets = view.findViewById(R.id.spinnerPets);

        tvTotalVaccinations =
                view.findViewById(R.id.tvTotalVaccinations);

        tvUpcomingVaccinations =
                view.findViewById(R.id.tvUpcomingVaccinations);

        tvAlertEmpty =
                view.findViewById(R.id.tvAlertEmpty);

        tvHistoryEmpty =
                view.findViewById(R.id.tvHistoryEmpty);

        tvError = view.findViewById(R.id.tvError);

        layoutAlerts =
                view.findViewById(R.id.layoutAlerts);

        layoutVaccinationHistory =
                view.findViewById(R.id.layoutVaccinationHistory);

        btnAddVaccination =
                view.findViewById(R.id.btnAddVaccination);

        progressBar =
                view.findViewById(R.id.progressBar);

        syncBellCountToParentHeader();
    }

    /** Cho phép nút Chuông trên Header của Page_User mở trực tiếp danh sách cảnh báo. */
    public void openAlertDialogFromHeader() {
        showVaccinationNotifications();
    }

    private void syncBellCountToParentHeader() {
        if (historyOnly || !isAdded()) return;
        Fragment parent = getParentFragment();
        if (parent instanceof Page_User) {
            ((Page_User) parent).updateBellAlertCount(currentHealthAlerts.size());
        }
    }

    private boolean isNightTheme() {
        if (sessionManager != null) {
            return sessionManager.isDarkMode();
        }
        int nightModeFlags = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private int getThemePrimaryTextColor() {
        return ContextCompat.getColor(requireContext(), R.color.stitch_on_surface);
    }

    private int getThemeSecondaryTextColor() {
        return ContextCompat.getColor(requireContext(), R.color.stitch_on_surface_variant);
    }

    /**
     * Màn hình Sổ tiêm chủng chính hiển thị bộ chọn thú cưng,
     * thống kê và danh sách cảnh báo trực quan (nút chuông nằm trên Header Page_User).
     */
    private void configureMainVaccineScreen(View root) {
        View standaloneHeader = root.findViewById(R.id.headerVaccineHistoryStandalone);
        if (standaloneHeader != null) standaloneHeader.setVisibility(View.GONE);
        View historyHeading = root.findViewById(R.id.tvHistorySectionHeading);
        if (historyHeading != null) historyHeading.setVisibility(View.GONE);
        if (layoutVaccinationHistory != null) layoutVaccinationHistory.setVisibility(View.GONE);
        if (tvHistoryEmpty != null) tvHistoryEmpty.setVisibility(View.GONE);
    }

    /** Chỉ giữ thanh Header độc lập, bộ chọn thú cưng và danh sách hồ sơ khi mở từ menu Lịch sử. */
    private void configureHistoryOnlyScreen(View root) {
        View standaloneHeader = root.findViewById(R.id.headerVaccineHistoryStandalone);
        if (standaloneHeader != null) {
            standaloneHeader.setVisibility(View.VISIBLE);
            if (isAdmin()) {
                standaloneHeader.setBackgroundColor(
                        ContextCompat.getColor(requireContext(), R.color.stitch_header_admin));
            }
        }
        View btnBack = root.findViewById(R.id.btnVaccineHistoryBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());
        }
        View titleRow = root.findViewById(R.id.layoutVaccineTitleRow);
        if (titleRow != null) titleRow.setVisibility(View.GONE);
        View statsRow = root.findViewById(R.id.layoutVaccineStatsRow);
        if (statsRow != null) statsRow.setVisibility(View.GONE);
        View alertHeading = root.findViewById(R.id.tvAlertSectionHeading);
        if (alertHeading != null) alertHeading.setVisibility(View.GONE);
        if (layoutAlerts != null) layoutAlerts.setVisibility(View.GONE);
        if (tvAlertEmpty != null) tvAlertEmpty.setVisibility(View.GONE);
    }

    private View findScrollContent(View root) {
        if (root instanceof ScrollView) {
            ScrollView scroll = (ScrollView) root;
            return scroll.getChildCount() > 0 ? scroll.getChildAt(0) : root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findScrollContent(group.getChildAt(i));
                if (found != null && found != group.getChildAt(i)) return found;
                if (group.getChildAt(i) instanceof ScrollView) {
                    ScrollView scroll = (ScrollView) group.getChildAt(i);
                    return scroll.getChildCount() > 0 ? scroll.getChildAt(0) : scroll;
                }
            }
        }
        return root;
    }

    private void hideSectionAtContentLevel(View root, View target) {
        if (target == null) return;
        View content = findScrollContent(root);
        View current = target;
        while (current.getParent() instanceof View && current.getParent() != content) {
            current = (View) current.getParent();
        }
        if (current != content) current.setVisibility(View.GONE);
        else target.setVisibility(View.GONE);
    }

    private void updateHistoryHeading(View view) {
        if (view != null && view.getId() == R.id.tvVaccinePageTitle) {
            return;
        }
        if (view instanceof TextView) {
            TextView textView = (TextView) view;
            CharSequence value = textView.getText();
            if (value != null) {
                String text = value.toString().toLowerCase(Locale.ROOT);
                if (text.contains("cảnh báo tiêm phòng")
                        || text.contains("cảnh báo tiêm chủng")) {
                    textView.setVisibility(View.GONE);
                } else if (text.contains("lịch sử tiêm chủng")
                        || text.equals("💉 sổ tiêm chủng")
                        || text.equals("sổ tiêm chủng")) {
                    textView.setVisibility(View.GONE);
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                updateHistoryHeading(group.getChildAt(i));
            }
        }
    }

    /** Tiêu đề cảnh báo nằm cùng một hàng với nút chuông thông báo. */
    private void setupAlertNotificationHeader(View root) {
        if (layoutAlerts == null) {
            return;
        }

        // Ẩn tiêu đề cũ trong XML để tránh hiển thị trùng.
        hideOldAlertHeading(root);

        // Đặt thanh thông báo ở đầu nội dung fragment, phía trên tiêu đề,
        // bộ chọn thú cưng và các thẻ thống kê.
        View contentView = findScrollContent(root);
        if (!(contentView instanceof ViewGroup)) {
            return;
        }
        ViewGroup content = (ViewGroup) contentView;

        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setColor(Color.parseColor(isNightTheme() ? "#1E293B" : "#ECFDF5"));
        headerBg.setCornerRadius(dpToPx(16));
        headerBg.setStroke(dpToPx(1), Color.parseColor("#10B981"));
        header.setBackground(headerBg);

        TextView title = new TextView(requireContext());
        title.setText("💉 Cảnh báo tiêm phòng");
        title.setTextColor(getThemePrimaryTextColor());
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);

        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, titleParams);

        btnVaccinationNotifications = new Button(requireContext());
        btnVaccinationNotifications.setAllCaps(false);
        btnVaccinationNotifications.setText("🔔 0");
        btnVaccinationNotifications.setTextColor(Color.WHITE);
        btnVaccinationNotifications.setTextSize(14);
        btnVaccinationNotifications.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btnVaccinationNotifications.setPadding(dpToPx(14), 0, dpToPx(14), 0);
        btnVaccinationNotifications.setMinWidth(dpToPx(68));
        btnVaccinationNotifications.setMinHeight(dpToPx(40));
        GradientDrawable buttonBackground = new GradientDrawable();
        buttonBackground.setColor(Color.parseColor("#059669"));
        buttonBackground.setCornerRadius(dpToPx(20));
        btnVaccinationNotifications.setBackground(buttonBackground);
        btnVaccinationNotifications.setOnClickListener(v -> showVaccinationNotifications());
        header.addView(btnVaccinationNotifications);

        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.setMargins(0, dpToPx(2), 0, dpToPx(12));
        content.addView(header, 0, headerParams);
    }

    private void hideOldAlertHeading(View view) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                String value = text.toString().toLowerCase(Locale.ROOT);
                if (value.contains("cảnh báo tiêm phòng")
                        || value.contains("cảnh báo tiêm chủng")) {
                    view.setVisibility(View.GONE);
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideOldAlertHeading(group.getChildAt(i));
            }
        }
    }

    /** Mở danh sách chi tiết các mũi tiêm khi người dùng nhấn nút chuông. */
    private void showVaccinationNotifications() {
        if (!isAdded()) return;

        ScrollView scrollView = new ScrollView(requireContext());
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(4));
        scrollView.addView(content);

        if (currentHealthAlerts.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("✅ Hiện không có mũi tiêm quá hạn hoặc sắp đến hạn.");
            empty.setTextColor(getThemeSecondaryTextColor());
            empty.setTextSize(15);
            empty.setPadding(dpToPx(8), dpToPx(18), dpToPx(8), dpToPx(18));
            content.addView(empty);
        } else {
            for (VaccinationRecord record : currentHealthAlerts) {
                String dueDate = record.getNextDueDate();
                String information =
                        "⚠️ Vaccine: " + safeText(record.getVaccineName())
                                + "\n📅 Ngày tiêm tiếp theo: " + safeText(dueDate)
                                + "\n🏥 Phòng khám: " + safeText(record.getClinicName())
                                + "\n📌 Trạng thái: " + getVaccinationStatus(dueDate);
                addInfoCard(content, information, dueDate);
            }
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Thông báo tiêm phòng")
                .setView(scrollView)
                .setPositiveButton("Đóng", null)
                .show();
    }

    private boolean isAdmin() {
        return sessionManager != null
                && "ADMIN".equalsIgnoreCase(sessionManager.getRole());
    }

    private boolean isUser() {
        return sessionManager != null
                && "USER".equalsIgnoreCase(sessionManager.getRole());
    }

    private void loadPets() {

        if (userId == null || !isAdded()) {
            return;
        }

        showLoading(true);
        hideError();

        spinnerPets.setEnabled(false);
        btnAddVaccination.setEnabled(false);

        cancelCall(petsCall);

        petsCall = isAdmin()
                ? petWeightApi.searchAllPets("", "", null)
                : petWeightApi.getPetsByUser(userId);

        petsCall.enqueue(new Callback<List<Pet>>() {

            @Override
            public void onResponse(
                    Call<List<Pet>> call,
                    Response<List<Pet>> response
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                showLoading(false);
                spinnerPets.setEnabled(true);

                if (response.isSuccessful() && response.body() != null) {

                    petList.clear();
                    petList.addAll(response.body());

                    if (petList.isEmpty()) {

                        selectedPetId = null;

                        btnAddVaccination.setEnabled(false);
                        spinnerPets.setEnabled(false);

                        clearVaccinationData();

                        showError("Bạn chưa có thú cưng nào.");

                        return;
                    }

                    setupPetSpinner();

                } else {

                    selectedPetId = null;

                    btnAddVaccination.setEnabled(false);

                    clearVaccinationData();

                    showError(
                            "Không thể tải danh sách thú cưng. Mã lỗi: "
                                    + response.code()
                    );
                }
            }

            @Override
            public void onFailure(
                    Call<List<Pet>> call,
                    Throwable t
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                showLoading(false);

                spinnerPets.setEnabled(false);
                btnAddVaccination.setEnabled(false);

                showError("Lỗi kết nối: " + t.getMessage());
            }
        });
    }

    private void setupPetSpinner() {

        if (!isAdded() || petList.isEmpty()) {
            return;
        }

        List<String> petNames = new ArrayList<>();

        for (Pet pet : petList) {

            String name = pet.getName();
            String species = pet.getSpecies();

            if (name == null || name.trim().isEmpty()) {
                name = "Thú cưng";
            }

            if (species == null || species.trim().isEmpty()) {
                species = "Chưa xác định";
            }

            petNames.add(name + " - " + species);
        }

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        requireContext(),
                        android.R.layout.simple_spinner_item,
                        petNames
                );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerPets.setAdapter(adapter);

        spinnerPets.setEnabled(true);
        btnAddVaccination.setEnabled(
                isAdmin()
        );

        spinnerPets.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id
                    ) {

                        if (position < 0 || position >= petList.size()) {
                            return;
                        }

                        Pet selectedPet = petList.get(position);

                        Long newPetId = selectedPet.getId();

                        if (newPetId == null || newPetId <= 0) {
                            showError("ID thú cưng không hợp lệ.");
                            return;
                        }

                        if (newPetId.equals(selectedPetId)) {
                            return;
                        }

                        selectedPetId = newPetId;

                        hideError();

                        cancelCall(historyCall);
                        cancelCall(alertsCall);

                        clearVaccinationData();

                        // Luôn tải lịch sử theo petId để cập nhật Tổng mũi tiêm.
                        loadVaccinationHistory();

                        // Màn hình chính mới cần tải cảnh báo và số sắp đến hạn.
                        if (!historyOnly) {
                            loadHealthAlerts();
                        }
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent
                    ) {

                        selectedPetId = null;

                        cancelCall(historyCall);
                        cancelCall(alertsCall);

                        clearVaccinationData();

                        btnAddVaccination.setEnabled(false);
                    }
                }
        );

        spinnerPets.setSelection(0);
    }

    private void loadVaccinationHistory() {

        if (selectedPetId == null || userId == null || !isAdded()) {
            return;
        }

        final Long requestedPetId = selectedPetId;

        cancelCall(historyCall);

        historyCall = vaccinationApi.getVaccinationsByPet(requestedPetId);

        historyCall.enqueue(new Callback<List<VaccinationRecord>>() {

            @Override
            public void onResponse(
                    Call<List<VaccinationRecord>> call,
                    Response<List<VaccinationRecord>> response
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                if (!requestedPetId.equals(selectedPetId)) {
                    return;
                }

                if (response.isSuccessful() && response.body() != null) {

                    displayVaccinationHistory(response.body());

                } else {

                    layoutVaccinationHistory.removeAllViews();

                    tvTotalVaccinations.setText("0");

                    tvHistoryEmpty.setText(
                            "Không thể tải lịch sử tiêm chủng. Mã lỗi: "
                                    + response.code()
                    );

                    tvHistoryEmpty.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(
                    Call<List<VaccinationRecord>> call,
                    Throwable t
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                if (!requestedPetId.equals(selectedPetId)) {
                    return;
                }

                tvHistoryEmpty.setText(
                        "Lỗi tải lịch sử: " + t.getMessage()
                );

                tvHistoryEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    private void displayVaccinationHistory(
            List<VaccinationRecord> records
    ) {
        layoutVaccinationHistory.removeAllViews();

        tvTotalVaccinations.setText(String.valueOf(records.size()));

        if (records.isEmpty()) {
            tvHistoryEmpty.setText("Chưa có lịch sử tiêm chủng.");
            tvHistoryEmpty.setVisibility(View.VISIBLE);
            return;
        }

        tvHistoryEmpty.setVisibility(View.GONE);

        for (VaccinationRecord record : records) {

            String nextDueDate = record.getNextDueDate();

            String information =
                    "💉 Vaccine: " + safeText(record.getVaccineName())
                            + "\n📅 Ngày tiêm: "
                            + safeText(record.getInjectionDate())
                            + "\n⏰ Ngày tiêm tiếp theo: "
                            + safeText(nextDueDate)
                            + "\n🏥 Phòng khám: "
                            + safeText(record.getClinicName())
                            + "\n📌 Trạng thái: "
                            + getVaccinationStatus(nextDueDate);

            // Hiển thị thông tin hồ sơ
            addInfoCard(
                    layoutVaccinationHistory,
                    information,
                    nextDueDate
            );

            // Hiển thị ảnh dấu mộc từ Backend
            addStampImage(
                    layoutVaccinationHistory,
                    record.getStampImageUrl()
            );

            if (isAdmin()) {
                // ADMIN chỉ quản lý thông tin hồ sơ tiêm chủng.
                addAdminRecordActions(layoutVaccinationHistory, record);
            } else if (isUser()) {
                // USER chỉ được tải/thay ảnh dấu mộc của hồ sơ đã tồn tại.
                addUserStampUploadButton(layoutVaccinationHistory, record);
            }
        }
    }

    /** Tạo nút tải/thay ảnh dấu mộc dành riêng cho USER. */
    private void addUserStampUploadButton(
            LinearLayout parent,
            VaccinationRecord record
    ) {
        if (!isAdded() || parent == null || record == null
                || record.getId() == null || !isUser()) {
            return;
        }

        boolean hasStamp = !TextUtils.isEmpty(record.getStampImageUrl());

        com.google.android.material.button.MaterialButton button =
                new com.google.android.material.button.MaterialButton(requireContext());

        button.setText(hasStamp
                ? "Thay ảnh dấu mộc"
                : "Tải ảnh dấu mộc");
        button.setTextSize(13.5f);
        button.setTextColor(ContextCompat.getColor(requireContext(), R.color.stitch_on_primary_solid));
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setCornerRadius(dpToPx(12));
        button.setBackgroundTintList(
                ContextCompat.getColorStateList(requireContext(), R.color.stitch_primary_solid)
        );
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(dpToPx(8), 0, dpToPx(8), 0);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(44)
        );
        params.setMargins(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(14));
        parent.addView(button, params);

        button.setOnClickListener(v -> {
            if (!isUser()) {
                showToast("Bạn không có quyền tải ảnh dấu mộc.");
                return;
            }

            pendingStampRecordId = record.getId();
            stampUploadLauncher.launch("image/*");
        });
    }

    /** Gửi riêng ảnh dấu mộc; không gửi các trường thông tin vaccine. */
    private void uploadStampForUser(Long recordId, Uri imageUri) {
        if (!isAdded() || !isUser()) {
            showToast("Bạn không có quyền tải ảnh dấu mộc.");
            return;
        }

        if (recordId == null || imageUri == null) {
            showToast("Không tìm thấy hồ sơ hoặc ảnh được chọn.");
            return;
        }

        MultipartBody.Part stampImagePart;
        try {
            stampImagePart = createStampImagePart(imageUri);
        } catch (Exception e) {
            showToast("Không thể đọc ảnh dấu mộc: " + e.getMessage());
            return;
        }

        showLoading(true);

        vaccinationApi.uploadVaccinationStamp(recordId, stampImagePart)
                .enqueue(new Callback<VaccinationRecord>() {
                    @Override
                    public void onResponse(
                            Call<VaccinationRecord> call,
                            Response<VaccinationRecord> response
                    ) {
                        if (!isAdded() || call.isCanceled()) {
                            return;
                        }

                        showLoading(false);

                        if (response.isSuccessful()) {
                            showToast("Tải ảnh dấu mộc thành công.");
                            loadVaccinationHistory();
                            loadHealthAlerts();
                        } else {
                            String message = "Không thể tải ảnh dấu mộc. Mã lỗi: "
                                    + response.code();
                            try {
                                if (response.errorBody() != null) {
                                    message += "\n" + response.errorBody().string();
                                }
                            } catch (Exception ignored) {
                            }
                            showError(message);
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<VaccinationRecord> call,
                            Throwable t
                    ) {
                        if (!isAdded() || call.isCanceled()) {
                            return;
                        }
                        showLoading(false);
                        showError("Lỗi tải ảnh dấu mộc: " + t.getMessage());
                    }
                });
    }

    private void addAdminRecordActions(
            LinearLayout parent,
            VaccinationRecord record
    ) {
        if (!isAdded() || parent == null || record == null) {
            return;
        }

        LinearLayout actions = new LinearLayout(requireContext());
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(
                dpToPx(12),
                0,
                dpToPx(12),
                dpToPx(12)
        );

        int greenColor = ContextCompat.getColor(requireContext(), R.color.stitch_primary_solid);

        com.google.android.material.button.MaterialButton edit =
                createVaccinationActionButton("Sửa", greenColor);

        com.google.android.material.button.MaterialButton delete =
                createVaccinationActionButton("Xóa", ContextCompat.getColor(requireContext(), R.color.stitch_error_solid));

        // Hai nút có chiều rộng bằng nhau.
        LinearLayout.LayoutParams editParams =
                new LinearLayout.LayoutParams(
                        0,
                        dpToPx(42),
                        1f
                );

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        0,
                        dpToPx(42),
                        1f
                );

        // Dùng Space để tạo khoảng trống cố định, không phụ thuộc margin của Button.
        Space gap = new Space(requireContext());
        LinearLayout.LayoutParams gapParams =
                new LinearLayout.LayoutParams(
                        dpToPx(14),
                        1
                );

        actions.addView(edit, editParams);
        actions.addView(gap, gapParams);
        actions.addView(delete, deleteParams);

        edit.setOnClickListener(v -> showVaccinationDialog(record));

        delete.setOnClickListener(v ->
                new AlertDialog.Builder(requireContext())
                        .setTitle("Xóa hồ sơ tiêm chủng")
                        .setMessage("Bạn có chắc chắn muốn xóa hồ sơ này không?")
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton(
                                "Xóa",
                                (dialog, which) -> deleteVaccination(record)
                        )
                        .show()
        );

        parent.addView(
                actions,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                )
        );
    }

    private com.google.android.material.button.MaterialButton
    createVaccinationActionButton(String label, int backgroundColor) {

        com.google.android.material.button.MaterialButton button =
                new com.google.android.material.button.MaterialButton(requireContext());

        button.setText(label);
        button.setTextSize(14);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setCornerRadius(dpToPx(11));
        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(backgroundColor)
        );

        // Chỉ dùng các API được hỗ trợ; không gọi setInsetLeft/Right.
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(
                dpToPx(8),
                0,
                dpToPx(8),
                0
        );

        return button;
    }

    private void deleteVaccination(VaccinationRecord record) {
        if (!isAdmin() || record.getId() == null) {
            showToast("Bạn không có quyền xóa hồ sơ.");
            return;
        }
        vaccinationApi.deleteVaccination(record.getId()).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> response) {
                if (!isAdded()) return;
                if (response.isSuccessful()) {
                    showToast("Đã xóa hồ sơ tiêm chủng.");
                    loadVaccinationHistory();
                    loadHealthAlerts();
                } else showError("Không thể xóa hồ sơ. Mã lỗi: " + response.code());
            }
            @Override public void onFailure(Call<Void> call, Throwable t) {
                if (isAdded()) showError("Lỗi xóa hồ sơ: " + t.getMessage());
            }
        });
    }

    public void refreshHealthAlerts() {

        if (!isAdded()) {
            return;
        }

        if (selectedPetId == null) {
            return;
        }

        loadHealthAlerts();
    }

    private void loadHealthAlerts() {

        if (historyOnly || !isAdded() || selectedPetId == null) {
            return;
        }

        // Nếu người dùng tắt cảnh báo 7 ngày, xóa dữ liệu cũ của thú cưng.
        if (sessionManager != null
                && !sessionManager.isAlert7DaysEnabled()) {

            cancelCall(alertsCall);
            currentHealthAlerts.clear();

            if (btnVaccinationNotifications != null) {
                btnVaccinationNotifications.setText("0");
            }
            syncBellCountToParentHeader();
            if (tvUpcomingVaccinations != null) {
                tvUpcomingVaccinations.setText("0");
            }
            if (layoutAlerts != null) {
                layoutAlerts.removeAllViews();
                layoutAlerts.setVisibility(View.GONE);
            }
            if (tvAlertEmpty != null) {
                tvAlertEmpty.setText("Bạn đã tắt cảnh báo tiêm chủng trước 7 ngày trong Menu trượt.");
                tvAlertEmpty.setVisibility(View.VISIBLE);
            }
            return;
        }

        if (userId == null) {
            return;
        }

        // Ghi nhớ petId của request để bỏ qua phản hồi cũ khi người dùng đổi thú cưng.
        final Long requestedPetId = selectedPetId;
        cancelCall(alertsCall);

        // Theo VaccinationApi hiện tại: getHealthAlerts() không nhận tham số.
        alertsCall = vaccinationApi.getHealthAlerts();

        alertsCall.enqueue(new Callback<List<VaccinationRecord>>() {

            @Override
            public void onResponse(
                    Call<List<VaccinationRecord>> call,
                    Response<List<VaccinationRecord>> response
            ) {
                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                // Không cập nhật UI nếu người dùng đã chuyển sang thú cưng khác.
                if (!requestedPetId.equals(selectedPetId)) {
                    return;
                }

                if (response.isSuccessful() && response.body() != null) {
                    List<VaccinationRecord> petAlerts = new ArrayList<>();

                    for (VaccinationRecord record : response.body()) {
                        if (record != null
                                && record.getPetId() != null
                                && requestedPetId.equals(record.getPetId())) {
                            petAlerts.add(record);
                        }
                    }

                    displayHealthAlerts(petAlerts);
                } else {
                    currentHealthAlerts.clear();
                    layoutAlerts.removeAllViews();
                    layoutAlerts.setVisibility(View.GONE);
                    tvUpcomingVaccinations.setText("0");

                    if (btnVaccinationNotifications != null) {
                        btnVaccinationNotifications.setText("0");
                    }
                    syncBellCountToParentHeader();
                    if (tvAlertEmpty != null) {
                        tvAlertEmpty.setText(
                                "Không thể tải cảnh báo tiêm chủng. Mã lỗi: "
                                        + response.code()
                        );
                        tvAlertEmpty.setVisibility(View.GONE);
                    }
                    showToast("Không thể tải cảnh báo tiêm chủng. Mã lỗi: "
                            + response.code());
                }
            }

            @Override
            public void onFailure(
                    Call<List<VaccinationRecord>> call,
                    Throwable t
            ) {
                if (!isAdded() || call.isCanceled()) {
                    return;
                }
                if (!requestedPetId.equals(selectedPetId)) {
                    return;
                }

                currentHealthAlerts.clear();
                if (btnVaccinationNotifications != null) {
                    btnVaccinationNotifications.setText("0");
                }
                syncBellCountToParentHeader();
                if (tvUpcomingVaccinations != null) {
                    tvUpcomingVaccinations.setText("0");
                }
                if (tvAlertEmpty != null) {
                    tvAlertEmpty.setVisibility(View.GONE);
                }
                showToast("Lỗi tải cảnh báo: " + t.getMessage());
            }
        });
    }

    private void displayHealthAlerts(List<VaccinationRecord> alerts) {
        if (!isAdded()) {
            return;
        }

        layoutAlerts.removeAllViews();
        currentHealthAlerts.clear();
        if (alerts != null) {
            currentHealthAlerts.addAll(alerts);
        }

        // Nút chuông đếm tất cả cảnh báo của thú cưng đang chọn.
        if (btnVaccinationNotifications != null) {
            btnVaccinationNotifications.setText(String.valueOf(currentHealthAlerts.size()));
        }
        syncBellCountToParentHeader();

        // Thẻ "Sắp đến hạn" chỉ đếm các mũi trong 7 ngày tới,
        // không cộng các mũi đã quá hạn.
        int upcomingCount = 0;
        for (VaccinationRecord record : currentHealthAlerts) {
            if (record != null
                    && "Sắp đến hạn".equals(
                    getVaccinationStatus(record.getNextDueDate()))) {
                upcomingCount++;
            }
        }

        if (tvUpcomingVaccinations != null) {
            tvUpcomingVaccinations.setText(String.valueOf(upcomingCount));
        }

        // Hiển thị trực tiếp danh sách thẻ cảnh báo trên màn hình chính + trong nút chuông.
        if (currentHealthAlerts.isEmpty()) {
            layoutAlerts.setVisibility(View.GONE);
            if (tvAlertEmpty != null) {
                tvAlertEmpty.setText("Thú cưng hiện không có mũi tiêm quá hạn hoặc sắp đến hạn trong 7 ngày tới.");
                tvAlertEmpty.setVisibility(View.VISIBLE);
            }
        } else {
            if (tvAlertEmpty != null) {
                tvAlertEmpty.setVisibility(View.GONE);
            }
            layoutAlerts.setVisibility(View.VISIBLE);
            for (VaccinationRecord record : currentHealthAlerts) {
                String dueDate = record.getNextDueDate();
                String information =
                        "⚠️ Vaccine: " + safeText(record.getVaccineName())
                                + "\n📅 Ngày tiêm tiếp theo: " + safeText(dueDate)
                                + "\n🏥 Phòng khám: " + safeText(record.getClinicName())
                                + "\n📌 Trạng thái: " + getVaccinationStatus(dueDate);
                addInfoCard(layoutAlerts, information, dueDate);
            }
        }
    }

    private void showAddVaccinationDialog() {
        showVaccinationDialog(null);
    }

    private static final String[] COMMON_VACCINES = new String[]{
            "Vắc-xin 5 bệnh (Chó - DHPPi)",
            "Vắc-xin 7 bệnh (Chó - DHPPi + L)",
            "Vắc-xin phòng Dại (Rabies)",
            "Vắc-xin 4 bệnh (Mèo - FVRCP)",
            "Vắc-xin 3 bệnh (Mèo - FPV/FHV/FCV)",
            "Vắc-xin phòng nấm da",
            "Vắc-xin Lepto & Corona"
    };

    private void showVaccinationDialog(@Nullable VaccinationRecord editing) {

        if (!isAdded() || selectedPetId == null) {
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

        AlertDialog dialog =
                new AlertDialog.Builder(requireContext())
                        .setTitle(editing == null
                                ? "Thêm hồ sơ tiêm chủng"
                                : "Cập nhật hồ sơ tiêm chủng")
                        .setView(dialogView)
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Lưu", null)
                        .create();

        dialog.setOnShowListener(d -> {

            Button saveButton =
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE);

            saveButton.setOnClickListener(v -> {
                FormErrorHelper.clearAll(tilVaccineName, tilInjectionDate, tilNextDueDate);

                String vaccineName = actvVaccineName.getText().toString().trim();
                String injectionDate = edtInjectionDate.getText().toString().trim();
                String nextDueDate = edtNextDueDate.getText().toString().trim();
                String clinicName = edtClinicName.getText().toString().trim();

                boolean hasError = false;
                if (TextUtils.isEmpty(vaccineName)) {
                    FormErrorHelper.showError(tilVaccineName, actvVaccineName, "Vui lòng chọn hoặc nhập tên vắc-xin");
                    hasError = true;
                }
                if (!isValidDate(injectionDate)) {
                    FormErrorHelper.showError(tilInjectionDate, edtInjectionDate, "Vui lòng chọn ngày tiêm hợp lệ");
                    hasError = true;
                } else {
                    String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                    if (injectionDate.compareTo(today) > 0) {
                        FormErrorHelper.showError(tilInjectionDate, edtInjectionDate, "Ngày tiêm không được lớn hơn hôm nay");
                        hasError = true;
                    }
                }
                if (!isValidDate(nextDueDate)) {
                    FormErrorHelper.showError(tilNextDueDate, edtNextDueDate, "Vui lòng chọn ngày tiêm tiếp theo");
                    hasError = true;
                } else if (isValidDate(injectionDate) && nextDueDate.compareTo(injectionDate) <= 0) {
                    FormErrorHelper.showError(tilNextDueDate, edtNextDueDate, "Ngày tiêm tiếp theo phải sau ngày tiêm");
                    hasError = true;
                }

                if (hasError) return;

                createVaccination(
                        editing,
                        vaccineName,
                        injectionDate,
                        nextDueDate,
                        clinicName,
                        dialog
                );
            });
        });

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

    private EditText createEditText(String hint) {

        EditText editText = new EditText(requireContext());

        editText.setHint(hint);
        editText.setSingleLine(true);

        return editText;
    }

    private void attachDatePicker(EditText editText) {
        editText.setFocusable(false);
        editText.setClickable(true);
        editText.setOnClickListener(v -> {
            if (!isAdded()) return;
            java.util.Calendar cal = java.util.Calendar.getInstance();
            String currentText = editText.getText().toString().trim();
            if (isValidDate(currentText)) {
                try {
                    Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(currentText);
                    if (parsed != null) {
                        cal.setTime(parsed);
                    }
                } catch (Exception ignored) {
                }
            }
            new DatePickerDialog(
                    requireContext(),
                    (view, year, month, dayOfMonth) -> editText.setText(
                            String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                    ),
                    cal.get(java.util.Calendar.YEAR),
                    cal.get(java.util.Calendar.MONTH),
                    cal.get(java.util.Calendar.DAY_OF_MONTH)
            ).show();
        });
    }

    private void createVaccination(
            @Nullable VaccinationRecord editing,
            String vaccineName,
            String injectionDate,
            String nextDueDate,
            String clinicName,
            AlertDialog dialog
    ) {

        if (userId == null || selectedPetId == null) {

            showError(
                    "Không tìm thấy người dùng hoặc thú cưng."
            );

            return;
        }

        if (isCreatingVaccination) {
            return;
        }

        isCreatingVaccination = true;

        btnAddVaccination.setEnabled(false);

        RequestBody petIdBody =
                createPartFromString(
                        String.valueOf(selectedPetId)
                );

        RequestBody vaccineNameBody =
                createPartFromString(vaccineName);

        RequestBody injectionDateBody =
                createPartFromString(injectionDate);

        RequestBody nextDueDateBody =
                createPartFromString(nextDueDate);

        RequestBody clinicNameBody =
                createPartFromString(clinicName);

        // ADMIN không gửi ảnh dấu mộc khi thêm hoặc cập nhật hồ sơ.
        MultipartBody.Part stampImagePart = null;

        showLoading(true);

        final Long requestedPetId = selectedPetId;

        createCall = editing == null
                ? vaccinationApi.createVaccination(
                petIdBody, vaccineNameBody, injectionDateBody,
                nextDueDateBody, clinicNameBody, stampImagePart)
                : vaccinationApi.updateVaccination(
                editing.getId(), petIdBody, vaccineNameBody, injectionDateBody,
                nextDueDateBody, clinicNameBody, stampImagePart);

        createCall.enqueue(new Callback<VaccinationRecord>() {

            @Override
            public void onResponse(
                    Call<VaccinationRecord> call,
                    Response<VaccinationRecord> response
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                showLoading(false);

                isCreatingVaccination = false;

                btnAddVaccination.setEnabled(selectedPetId != null && isAdmin());

                if (response.isSuccessful() && response.body() != null) {

                    dialog.dismiss();

                    showToast(editing == null
                            ? "Thêm hồ sơ tiêm chủng thành công!"
                            : "Cập nhật hồ sơ tiêm chủng thành công!");

                    if (requestedPetId.equals(selectedPetId)) {

                        loadVaccinationHistory();
                        loadHealthAlerts();
                    }

                } else {

                    String errorMessage =
                            "Không thể thêm hồ sơ. Mã lỗi: "
                                    + response.code();

                    try {

                        if (response.errorBody() != null) {

                            errorMessage += "\n"
                                    + response.errorBody().string();
                        }

                    } catch (Exception ignored) {
                    }

                    showError(errorMessage);
                }
            }

            @Override
            public void onFailure(
                    Call<VaccinationRecord> call,
                    Throwable t
            ) {

                if (!isAdded() || call.isCanceled()) {
                    return;
                }

                showLoading(false);

                isCreatingVaccination = false;

                btnAddVaccination.setEnabled(selectedPetId != null && isAdmin());

                showError(
                        "Lỗi kết nối khi thêm hồ sơ: "
                                + t.getMessage()
                );
            }
        });
    }

    private MultipartBody.Part createStampImagePart(Uri imageUri)
            throws Exception {

        if (!isAdded()) {
            throw new Exception("Fragment không còn hoạt động.");
        }

        String mimeType =
                requireContext()
                        .getContentResolver()
                        .getType(imageUri);

        if (mimeType == null || !mimeType.startsWith("image/")) {
            throw new Exception("Tệp được chọn không phải hình ảnh.");
        }

        byte[] imageBytes;

        try (InputStream inputStream =
                     requireContext()
                             .getContentResolver()
                             .openInputStream(imageUri);
             ByteArrayOutputStream outputStream =
                     new ByteArrayOutputStream()) {

            if (inputStream == null) {
                throw new Exception("Không thể mở ảnh.");
            }

            byte[] buffer = new byte[4096];

            int length;

            while ((length = inputStream.read(buffer)) != -1) {

                outputStream.write(buffer, 0, length);

                if (outputStream.size() > 10 * 1024 * 1024) {
                    throw new Exception("Ảnh không được vượt quá 10MB.");
                }
            }

            imageBytes = outputStream.toByteArray();
        }

        if (imageBytes.length == 0) {
            throw new Exception("Ảnh không có dữ liệu.");
        }

        RequestBody requestBody =
                RequestBody.create(
                        MediaType.parse(mimeType),
                        imageBytes
                );

        String fileName =
                "vaccination_stamp." + extensionForMime(mimeType);

        return MultipartBody.Part.createFormData(
                "stampImage",
                fileName,
                requestBody
        );
    }

    private String extensionForMime(String mimeType) {

        if (mimeType == null) {
            return "jpg";
        }

        switch (mimeType.toLowerCase(Locale.US)) {

            case "image/png":
                return "png";

            case "image/webp":
                return "webp";

            case "image/jpeg":
                return "jpg";

            default:
                return "jpg";
        }
    }

    private RequestBody createPartFromString(String value) {

        return RequestBody.create(
                MediaType.parse("text/plain"),
                value == null ? "" : value
        );
    }

    private String getVaccinationStatus(String nextDueDate) {

        if (!isValidDate(nextDueDate)) {
            return "Chưa xác định";
        }

        try {

            SimpleDateFormat formatter =
                    new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            formatter.setLenient(false);

            Date dueDate = formatter.parse(nextDueDate);

            if (dueDate == null) {
                return "Chưa xác định";
            }

            java.util.Calendar todayCalendar =
                    java.util.Calendar.getInstance();

            todayCalendar.set(java.util.Calendar.HOUR_OF_DAY, 0);
            todayCalendar.set(java.util.Calendar.MINUTE, 0);
            todayCalendar.set(java.util.Calendar.SECOND, 0);
            todayCalendar.set(java.util.Calendar.MILLISECOND, 0);

            Date today = todayCalendar.getTime();

            java.util.Calendar limitCalendar =
                    (java.util.Calendar) todayCalendar.clone();

            limitCalendar.add(java.util.Calendar.DAY_OF_YEAR, 7);

            Date sevenDaysLater = limitCalendar.getTime();

            if (dueDate.before(today)) {
                return "Đã quá hạn";
            }

            if (!dueDate.after(sevenDaysLater)) {
                return "Sắp đến hạn";
            }

            return "Chưa đến hạn";

        } catch (Exception e) {

            return "Chưa xác định";
        }
    }

    private void addInfoCard(
            LinearLayout parent,
            String information,
            String nextDueDate
    ) {

        TextView textView = new TextView(requireContext());

        textView.setText(information);
        textView.setTextSize(14);
        textView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        textView.setLineSpacing(dpToPx(4), 1.0f);

        textView.setPadding(
                dpToPx(16),
                dpToPx(14),
                dpToPx(16),
                dpToPx(14)
        );

        int backgroundColor;
        int borderColor;
        int textColor;

        switch (getVaccinationStatus(nextDueDate)) {

            case "Đã quá hạn":
                backgroundColor = ContextCompat.getColor(requireContext(), R.color.stitch_error_container);
                borderColor = ContextCompat.getColor(requireContext(), R.color.stitch_error);
                textColor = ContextCompat.getColor(requireContext(), R.color.stitch_on_error_container);
                break;

            case "Sắp đến hạn":
                backgroundColor = ContextCompat.getColor(requireContext(), R.color.stitch_tertiary_container);
                borderColor = ContextCompat.getColor(requireContext(), R.color.stitch_tertiary);
                textColor = ContextCompat.getColor(requireContext(), R.color.stitch_on_tertiary_container);
                break;

            case "Chưa đến hạn":
                backgroundColor = ContextCompat.getColor(requireContext(), R.color.stitch_secondary_container);
                borderColor = ContextCompat.getColor(requireContext(), R.color.stitch_primary);
                textColor = ContextCompat.getColor(requireContext(), R.color.stitch_on_secondary_container);
                break;

            default:
                backgroundColor = ContextCompat.getColor(requireContext(), R.color.stitch_surface_card);
                borderColor = ContextCompat.getColor(requireContext(), R.color.stitch_outline_variant);
                textColor = getThemePrimaryTextColor();
                break;
        }

        textView.setTextColor(textColor);

        GradientDrawable background = new GradientDrawable();

        background.setColor(backgroundColor);
        background.setCornerRadius(dpToPx(14));
        background.setStroke(dpToPx(1), borderColor);

        textView.setBackground(background);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        params.setMargins(0, 0, 0, dpToPx(12));

        parent.addView(textView, params);
    }

    private String safeText(String value) {

        if (value == null || value.trim().isEmpty()) {
            return "Chưa cập nhật";
        }

        return value;
    }

    private boolean isValidDate(String date) {

        if (date == null
                || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {

            return false;
        }

        SimpleDateFormat format =
                new SimpleDateFormat(
                        "yyyy-MM-dd",
                        Locale.US
                );

        format.setLenient(false);

        ParsePosition position = new ParsePosition(0);

        Date parsedDate = format.parse(date, position);

        return parsedDate != null
                && position.getIndex() == date.length();
    }

    private int dpToPx(int dp) {

        return (int) (
                dp * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    private void showLoading(boolean isLoading) {

        if (progressBar != null) {

            progressBar.setVisibility(
                    isLoading ? View.VISIBLE : View.GONE
            );
        }
    }

    private void showError(String message) {

        if (tvError != null) {

            tvError.setText(message);

            tvError.setVisibility(View.VISIBLE);
        }
    }

    private void hideError() {

        if (tvError != null) {
            tvError.setVisibility(View.GONE);
        }
    }

    private void showToast(String message) {

        if (isAdded()) {

            Toast.makeText(
                    requireContext(),
                    message,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void clearVaccinationData() {

        currentHealthAlerts.clear();
        if (btnVaccinationNotifications != null) {
            btnVaccinationNotifications.setText("0");
        }
        syncBellCountToParentHeader();
        if (layoutAlerts != null) {
            layoutAlerts.removeAllViews();
            layoutAlerts.setVisibility(View.GONE);
        }

        if (layoutVaccinationHistory != null) {
            layoutVaccinationHistory.removeAllViews();
        }

        if (tvTotalVaccinations != null) {
            tvTotalVaccinations.setText("0");
        }

        if (tvUpcomingVaccinations != null) {
            tvUpcomingVaccinations.setText("0");
        }

        if (tvAlertEmpty != null) {
            tvAlertEmpty.setVisibility(View.GONE);
        }

        if (tvHistoryEmpty != null) {
            tvHistoryEmpty.setVisibility(View.GONE);
        }
    }

    private void cancelCall(Call<?> call) {

        if (call != null && !call.isCanceled()) {
            call.cancel();
        }
    }

    @Override
    public void onDestroyView() {

        cancelCall(petsCall);
        cancelCall(historyCall);
        cancelCall(alertsCall);
        cancelCall(createCall);

        pendingStampRecordId = null;

        super.onDestroyView();
    }
}
