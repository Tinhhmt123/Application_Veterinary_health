package com.example.healthy_pet.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.example.healthy_pet.MainActivity;
import com.example.healthy_pet.R;
import com.example.healthy_pet.models.Pet;
import com.example.healthy_pet.ui.auth.AccountFragment;
import com.example.healthy_pet.ui.component.StitchBottomNavView;
import com.example.healthy_pet.ui.map.ClinicBookingFragment;
import com.example.healthy_pet.ui.medical.MedicalHistoryFragment;
import com.example.healthy_pet.ui.pet.Manage_Pet_User;
import com.example.healthy_pet.ui.pet.Pet_Detail_Admin_User;
import com.example.healthy_pet.ui.vaccine.VaccineAlertFragment;
import com.google.android.material.button.MaterialButton;
import java.util.Arrays;
import java.util.List;

/**
 * Trang chính dành cho USER (gắn với page_user.xml)
 * Gồm 3 phần chuẩn Stitch:
 * 1. Top App Bar Deep Teal có nút thao tác góc phải đổi theo từng Tab
 * 2. Content ở giữa (userContentContainer)
 * 3. Thanh điều hướng dưới phẳng kiểu Stitch (5 mục)
 */
public class Page_User extends Fragment {

    private static final String KEY_SELECTED_TAB = "selected_user_tab";
    private static final String KEY_TAB_SUBTITLE = "current_user_subtitle";

    private TextView tvUserHeaderSubtitle;
    private View rootView;
    private View btnUserOpenDrawer;
    private View btnUserHeaderBack;
    private MaterialButton btnUserHeaderAction;
    private StitchBottomNavView footerUser;
    private int selectedTabIndex = 0;
    private int currentAlertCount = 0;
    private String currentTabSubtitle = "Cảnh báo y tế & Sổ tiêm chủng";
    private OnBackPressedCallback detailBackCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_user, container, false);
        tvUserHeaderSubtitle = rootView.findViewById(R.id.tvUserHeaderSubtitle);
        btnUserOpenDrawer = rootView.findViewById(R.id.btnUserOpenDrawer);
        btnUserHeaderBack = rootView.findViewById(R.id.btnUserHeaderBack);
        btnUserHeaderAction = rootView.findViewById(R.id.btnUserHeaderAction);
        footerUser = rootView.findViewById(R.id.footerUser);

        if (savedInstanceState != null) {
            selectedTabIndex = savedInstanceState.getInt(KEY_SELECTED_TAB, 0);
            currentTabSubtitle = savedInstanceState.getString(KEY_TAB_SUBTITLE, currentTabSubtitle);
        }

        View.OnClickListener openDrawerListener = v -> {
            if (getChildFragmentManager().getBackStackEntryCount() > 0) return;
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).openDrawer();
            }
        };
        btnUserOpenDrawer.setOnClickListener(openDrawerListener);
        rootView.findViewById(R.id.layoutUserHeaderTitle).setOnClickListener(openDrawerListener);
        btnUserHeaderBack.setOnClickListener(v -> {
            if (getChildFragmentManager().getBackStackEntryCount() > 0) {
                getChildFragmentManager().popBackStack();
            }
        });

        if (btnUserHeaderAction != null) {
            btnUserHeaderAction.setOnClickListener(v -> handleHeaderActionClick());
        }

        detailBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (getChildFragmentManager().getBackStackEntryCount() > 0) {
                    getChildFragmentManager().popBackStack();
                }
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), detailBackCallback);

        getChildFragmentManager().addOnBackStackChangedListener(this::syncHeaderAndFooterForBackStack);

        List<StitchBottomNavView.NavItem> userNavItems = Arrays.asList(
                new StitchBottomNavView.NavItem(R.drawable.ic_nav_alert_outline, "Cảnh báo"),
                new StitchBottomNavView.NavItem(R.drawable.ic_nav_paw_outline, "Thú cưng"),
                new StitchBottomNavView.NavItem(R.drawable.ic_nav_calendar_outline, "Đặt lịch"),
                new StitchBottomNavView.NavItem(R.drawable.ic_nav_medical_outline, "Bệnh án"),
                new StitchBottomNavView.NavItem(R.drawable.ic_nav_user_outline, "Tài khoản")
        );
        footerUser.setupTabs(userNavItems, false, selectedTabIndex);
        footerUser.setOnTabSelectedListener(this::selectUserTab);

        if (savedInstanceState == null) {
            selectUserTab(0);
        } else {
            syncHeaderAndFooterForBackStack();
        }

        return rootView;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_SELECTED_TAB, selectedTabIndex);
        outState.putString(KEY_TAB_SUBTITLE, currentTabSubtitle);
    }

    private void selectUserTab(int index) {
        selectedTabIndex = index;
        switch (index) {
            case 0:
                setCenterContent(new VaccineAlertFragment(), "Cảnh báo y tế & Sổ tiêm chủng");
                break;
            case 1:
                setCenterContent(new Manage_Pet_User(), "Hồ sơ thú cưng & Cân nặng");
                break;
            case 2:
                setCenterContent(new ClinicBookingFragment(), "Đặt lịch Khám/Spa & Bản đồ");
                break;
            case 3:
                setCenterContent(new MedicalHistoryFragment(), "Lịch sử khám & Thanh toán");
                break;
            case 4:
                setCenterContent(new AccountFragment(), "Hồ sơ cá nhân");
                break;
            default:
                break;
        }
        configureHeaderActionForTab(index);
    }

    /** Cập nhật số đếm thông báo chuông từ VaccineAlertFragment lên Header User. */
    public void updateBellAlertCount(int count) {
        currentAlertCount = Math.max(0, count);
        if (selectedTabIndex == 0 && getChildFragmentManager().getBackStackEntryCount() == 0) {
            configureHeaderActionForTab(0);
        }
    }

    private void configureHeaderActionForTab(int index) {
        if (btnUserHeaderAction == null || !isAdded()) return;
        boolean inSubPage = getChildFragmentManager().getBackStackEntryCount() > 0;
        if (inSubPage) {
            btnUserHeaderAction.setVisibility(View.GONE);
            return;
        }
        btnUserHeaderAction.setVisibility(View.VISIBLE);
        int padCompact = dp(9);
        int padPill = dp(12);

        switch (index) {
            case 0:
                btnUserHeaderAction.setIconResource(R.drawable.ic_ms_bell);
                btnUserHeaderAction.setText(String.valueOf(currentAlertCount));
                btnUserHeaderAction.setIconPadding(dp(5));
                btnUserHeaderAction.setPadding(padPill, 0, padPill, 0);
                btnUserHeaderAction.setBackgroundTintList(ContextCompat.getColorStateList(
                        requireContext(),
                        currentAlertCount > 0 ? R.color.stitch_error_solid : R.color.stitch_header_user_action
                ));
                btnUserHeaderAction.setContentDescription("Thông báo cảnh báo tiêm chủng");
                break;
            case 1:
                btnUserHeaderAction.setIconResource(R.drawable.ic_ms_add);
                btnUserHeaderAction.setText("Thêm mới");
                btnUserHeaderAction.setIconPadding(dp(4));
                btnUserHeaderAction.setPadding(padPill, 0, padPill, 0);
                btnUserHeaderAction.setBackgroundTintList(ContextCompat.getColorStateList(
                        requireContext(), R.color.stitch_header_user_action));
                btnUserHeaderAction.setContentDescription("Thêm thú cưng mới");
                break;
            case 2:
                btnUserHeaderAction.setIconResource(R.drawable.ic_ms_map);
                btnUserHeaderAction.setText("");
                btnUserHeaderAction.setIconPadding(0);
                btnUserHeaderAction.setPadding(padCompact, 0, padCompact, 0);
                btnUserHeaderAction.setBackgroundTintList(ContextCompat.getColorStateList(
                        requireContext(), R.color.stitch_header_user_action));
                btnUserHeaderAction.setContentDescription("Xem toàn bộ ghim bản đồ");
                break;
            case 3:
                btnUserHeaderAction.setIconResource(R.drawable.ic_ms_refresh);
                btnUserHeaderAction.setText("");
                btnUserHeaderAction.setIconPadding(0);
                btnUserHeaderAction.setPadding(padCompact, 0, padCompact, 0);
                btnUserHeaderAction.setBackgroundTintList(ContextCompat.getColorStateList(
                        requireContext(), R.color.stitch_header_user_action));
                btnUserHeaderAction.setContentDescription("Tải lại bệnh án");
                break;
            case 4:
                btnUserHeaderAction.setVisibility(View.GONE);
                break;
            default:
                btnUserHeaderAction.setVisibility(View.GONE);
                break;
        }
    }

    private void handleHeaderActionClick() {
        if (!isAdded()) return;
        Fragment center = getChildFragmentManager().findFragmentById(R.id.userContentContainer);
        switch (selectedTabIndex) {
            case 0:
                if (center instanceof VaccineAlertFragment) {
                    ((VaccineAlertFragment) center).openAlertDialogFromHeader();
                }
                break;
            case 1:
                if (center instanceof Manage_Pet_User) {
                    ((Manage_Pet_User) center).openAddPetDialogFromHeader();
                }
                break;
            case 2:
                if (center instanceof ClinicBookingFragment) {
                    ((ClinicBookingFragment) center).resetMapPinsFromHeader();
                }
                break;
            case 3:
                if (center instanceof MedicalHistoryFragment) {
                    ((MedicalHistoryFragment) center).reloadFromHeader();
                }
                break;
            case 4:
                if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).openDrawer();
                }
                break;
            default:
                break;
        }
    }

    public void openPetDetailPage(@NonNull Pet pet) {
        if (getChildFragmentManager().getBackStackEntryCount() > 0) {
            getChildFragmentManager().popBackStackImmediate();
        }
        String petTitle = pet.getName() != null && !pet.getName().isEmpty()
                ? "Chi tiết thú cưng: " + pet.getName()
                : "Chi tiết thú cưng";
        if (tvUserHeaderSubtitle != null) {
            tvUserHeaderSubtitle.setText(petTitle);
        }
        getChildFragmentManager()
                .beginTransaction()
                .replace(R.id.userContentContainer, Pet_Detail_Admin_User.newInstance(pet, false))
                .addToBackStack("pet_detail")
                .commit();
    }

    public void navigateToBooking() {
        if (getChildFragmentManager().getBackStackEntryCount() > 0) {
            getChildFragmentManager().popBackStackImmediate();
        }
        selectedTabIndex = 2;
        if (footerUser != null) {
            footerUser.setSelectedIndex(2, true);
        }
        setCenterContent(new ClinicBookingFragment(), "Đặt lịch Khám/Spa & Bản đồ");
        configureHeaderActionForTab(2);
    }

    private void syncHeaderAndFooterForBackStack() {
        if (rootView == null) return;
        boolean inSubPage = getChildFragmentManager().getBackStackEntryCount() > 0;
        if (detailBackCallback != null) {
            detailBackCallback.setEnabled(inSubPage);
        }
        if (footerUser != null) {
            footerUser.setVisibility(inSubPage ? View.GONE : View.VISIBLE);
        }
        if (btnUserOpenDrawer != null) {
            btnUserOpenDrawer.setVisibility(inSubPage ? View.GONE : View.VISIBLE);
        }
        if (btnUserHeaderBack != null) {
            btnUserHeaderBack.setVisibility(inSubPage ? View.VISIBLE : View.GONE);
        }
        if (!inSubPage && tvUserHeaderSubtitle != null) {
            tvUserHeaderSubtitle.setText(currentTabSubtitle);
        }
        configureHeaderActionForTab(selectedTabIndex);
    }

    private void setCenterContent(Fragment fragment, String subtitle) {
        if (getChildFragmentManager().getBackStackEntryCount() > 0) {
            getChildFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }
        currentTabSubtitle = subtitle;
        if (tvUserHeaderSubtitle != null) {
            tvUserHeaderSubtitle.setText(subtitle);
        }
        getChildFragmentManager()
                .beginTransaction()
                .replace(R.id.userContentContainer, fragment)
                .commit();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
