package com.fitconnect.support;

import com.fitconnect.auth.CurrentUser;

/** A member has written to the front desk. */
public record MemberWrote(CurrentUser member, Message message) {
}
