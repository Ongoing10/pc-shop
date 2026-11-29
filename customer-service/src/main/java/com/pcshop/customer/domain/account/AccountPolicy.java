package com.pcshop.customer.domain.account;

import com.pcshop.kernel.DomainException;

/** Quy tắc admin thao tác trên tài khoản: không tự khóa mình, không tự gỡ quyền ADMIN của mình. */
public final class AccountPolicy {

    private AccountPolicy() {
    }

    public static void checkRoleChange(String actorId, String targetId, AccessGrant grant) {
        if (actorId.equals(targetId) && !grant.isAdmin()) {
            throw DomainException.rule("Không thể tự gỡ quyền ADMIN của chính mình");
        }
    }

    public static void checkLock(String actorId, String targetId) {
        if (actorId.equals(targetId)) {
            throw DomainException.rule("Không thể tự khóa tài khoản của chính mình");
        }
    }
}
