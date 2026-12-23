package com.yagay.common.sdk.plugin;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** A portable capability declaration, not a grant and not executable plugin code. */
public final class YCapabilityProtocol {
    public static final String DECLARATION = "com.yagay.ycommon.HOST_CAPABILITIES";
    public static final int SCHEMA = 1;
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9]*(?:[.][a-z][a-z0-9]*){1,7}");
    private static final Pattern TOKEN = Pattern.compile("(hook|root):([a-z0-9.]{3,64})@([1-9][0-9]{0,2})");
    private YCapabilityProtocol() {}

    public enum Kind { HOOK, ROOT }

    public record Token(Kind kind, String name, int version) {
        public Token {
            if (kind == null || name == null || name.length() > 64 || !NAME.matcher(name).matches()
                    || version < 1 || version > 999) throw new IllegalArgumentException("invalid capability");
        }
        public String wire() { return (kind == Kind.HOOK ? "hook:" : "root:") + name + "@" + version; }
    }

    public static Token parseToken(String value) {
        if (value == null || value.length() > 74) throw new IllegalArgumentException("invalid capability");
        var m = TOKEN.matcher(value);
        if (!m.matches()) throw new IllegalArgumentException("invalid capability");
        return new Token(m.group(1).equals("hook") ? Kind.HOOK : Kind.ROOT, m.group(2), Integer.parseInt(m.group(3)));
    }

    /** v1 wire format: 1;kind:feature.name@version;... (maximum 32 declarations). */
    public static Set<Token> parse(String value) {
        if (value == null || value.length() > 2400) throw new IllegalArgumentException("invalid declaration");
        var pieces = value.split(";", -1);
        if (pieces.length < 2 || pieces.length > 33 || !Integer.toString(SCHEMA).equals(pieces[0]))
            throw new IllegalArgumentException("unsupported capability schema");
        Set<Token> tokens = new HashSet<>();
        for (int i=1; i<pieces.length; i++)
            if (!tokens.add(parseToken(pieces[i]))) throw new IllegalArgumentException("duplicate capability");
        return Collections.unmodifiableSet(tokens);
    }

    public record Selection(Set<Token> enabled, Set<Token> awaitingApproval, Set<Token> unsupported) {
        public Selection {
            enabled = Collections.unmodifiableSet(new HashSet<>(enabled));
            awaitingApproval = Collections.unmodifiableSet(new HashSet<>(awaitingApproval));
            unsupported = Collections.unmodifiableSet(new HashSet<>(unsupported));
        }
    }

    /** Call with the currently installed declaration and grants verified by the host. */
    public static Selection partition(Set<Token> declared, Set<Token> supported, Set<Token> approved) {
        var enabled = new HashSet<Token>();
        var waiting = new HashSet<Token>();
        var unsupported = new HashSet<Token>();
        for (var token : declared) {
            if (!supported.contains(token)) unsupported.add(token);
            else if (approved.contains(token)) enabled.add(token);
            else waiting.add(token);
        }
        return new Selection(enabled,waiting,unsupported);
    }
}
