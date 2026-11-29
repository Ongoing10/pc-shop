package com.pcshop.customer.domain;

import com.pcshop.customer.domain.account.AccessGrant;
import com.pcshop.customer.domain.account.AccountPolicy;
import com.pcshop.customer.domain.address.Address;
import com.pcshop.customer.domain.address.AddressBook;
import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quy tắc sổ địa chỉ và quyền tài khoản, kiểm tra thẳng trên domain. */
class AddressBookTest {

    private static final Address.Recipient WHO = new Address.Recipient("A", "0900000001");
    private static final Address.Location WHERE = new Address.Location("79", "HCM", "26734", "Bến Thành");

    private static Address saved(long id, boolean isDefault) {
        return Address.restore(id, WHO, WHERE, "1 Lê Lợi", isDefault);
    }

    @Test
    void firstAddressBecomesDefault() {
        AddressBook book = AddressBook.restore(UUID.randomUUID(), List.of());
        assertThat(book.add(WHO, WHERE, "x", false).isDefault()).isTrue();
    }

    @Test
    void onlyOneDefault() {
        AddressBook book = AddressBook.restore(UUID.randomUUID(), List.of(saved(1, true), saved(2, false)));
        book.makeDefault(2);
        assertThat(book.addresses()).filteredOn(Address::isDefault).extracting(Address::id).containsExactly(2L);
    }

    @Test
    void removingDefaultPromotesNewest() {
        AddressBook book = AddressBook.restore(UUID.randomUUID(), List.of(saved(1, true), saved(2, false), saved(3, false)));
        book.remove(1);
        assertThat(book.addresses()).filteredOn(Address::isDefault).extracting(Address::id).containsExactly(3L);
        assertThat(book.removed()).extracting(Address::id).containsExactly(1L);
    }

    @Test
    void atMostTenAddresses() {
        List<Address> ten = new ArrayList<>();
        for (long i = 1; i <= AddressBook.MAX_ADDRESSES; i++) {
            ten.add(saved(i, i == 1));
        }
        AddressBook book = AddressBook.restore(UUID.randomUUID(), ten);
        assertThatThrownBy(() -> book.add(WHO, WHERE, "x", false)).isInstanceOf(DomainException.class);
    }

    @Test
    void otherUsersAddressIsNotFound() {
        AddressBook book = AddressBook.restore(UUID.randomUUID(), List.of(saved(1, true)));
        assertThatThrownBy(() -> book.find(99)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.NOT_FOUND));
    }

    @Test
    void grantAcceptsOnlyAppRolesAndAdminCannotDemoteSelf() {
        assertThatThrownBy(() -> new AccessGrant(List.of("ROOT"), List.of())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new AccessGrant(List.of("CUSTOMER"), List.of()).requireStaff())
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> AccountPolicy.checkRoleChange("me", "me", new AccessGrant(List.of("STAFF"), null)))
                .isInstanceOf(DomainException.class);
        assertThat(new AccessGrant(List.of("STAFF", "STAFF"), List.of("product:write")).realmRoles())
                .containsExactly("STAFF");
    }
}
