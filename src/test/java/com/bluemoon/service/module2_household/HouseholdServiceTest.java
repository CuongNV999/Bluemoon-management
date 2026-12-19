package com.bluemoon.service.module2_household;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;

class HouseholdServiceTest {

    private HouseholdService householdService;

    @BeforeEach
    void setUp() {
        householdService = new HouseholdService();
    }

    @Test
    @DisplayName("Tách hộ: lỗi khi mã sổ hộ khẩu mới rỗng hoặc null")
    void splitHousehold_blankCode_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.splitHousehold(
                        "   ",
                        1,
                        101,
                        LocalDate.of(2026, 12, 7),
                        List.of(101, 102),
                        Map.of(101, "Chủ hộ", 102, "Con")
                )
        );
    }

    @Test
    @DisplayName("Tách hộ: lỗi khi danh sách nhân khẩu chuyển đi rỗng")
    void splitHousehold_emptyMemberList_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.splitHousehold(
                        "HK-202",
                        1,
                        101,
                        LocalDate.of(2026, 12, 7),
                        Collections.emptyList(),
                        Collections.emptyMap()
                )
        );
    }

    @Test
    @DisplayName("Tách hộ: lỗi khi chủ hộ mới không nằm trong danh sách tách")
    void splitHousehold_ownerNotInMovingList_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.splitHousehold(
                        "HK-202",
                        1,
                        999,
                        LocalDate.of(2026, 12, 7),
                        List.of(101, 102),
                        Map.of(101, "Thành viên", 102, "Con")
                )
        );
    }

    @Test
    @DisplayName("Nhập hộ: lỗi khi hộ nguồn trùng hộ đích")
    void mergeHousehold_sameSourceAndTarget_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.mergeHousehold(
                        1,
                        1,
                        Collections.emptyMap(),
                        true
                )
        );
    }

    @Test
    @DisplayName("Chuyển khẩu: lỗi khi danh sách nhân khẩu rỗng")
    void transferResidents_emptyResidentList_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.transferResidents(
                        Collections.emptyList(),
                        2,
                        Collections.emptyMap(),
                        "Thường trú"
                )
        );
    }

    @Test
    @DisplayName("Tạo hộ mới: lỗi khi mã hộ trống hoặc căn hộ không hợp lệ")
    void createHousehold_invalidInput_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.createHousehold("  ", 1, LocalDate.of(2026, 12, 17), "ACTIVE")
        );
        assertThrows(IllegalArgumentException.class, () ->
                householdService.createHousehold("HK-999", 0, LocalDate.of(2026, 12, 17), "ACTIVE")
        );
    }

    @Test
    @DisplayName("Xóa thành viên khỏi hộ: lỗi khi mã nhân khẩu không hợp lệ")
    void removeMemberFromHousehold_invalidResidentId_shouldThrowException() {
        assertThrows(IllegalArgumentException.class, () ->
                householdService.removeMemberFromHousehold(0)
        );
    }
}