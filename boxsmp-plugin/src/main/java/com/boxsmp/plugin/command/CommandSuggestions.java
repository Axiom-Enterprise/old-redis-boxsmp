package com.boxsmp.plugin.command;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marker annotations that bind command parameters to dynamic tab-completion
 * providers, registered in {@link CommandRegistrar}.
 */
final class CommandSuggestions {
    private CommandSuggestions() {
    }
}

/** Suggests names of currently online players. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
@interface PlayerNames {
}

/** Suggests the non-owner members of the sender's box. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
@interface MemberNames {
}

/** Suggests the players banned from the sender's box. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
@interface BannedNames {
}

/** Suggests the box names the sender currently has pending invites from. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
@interface InviteNames {
}
