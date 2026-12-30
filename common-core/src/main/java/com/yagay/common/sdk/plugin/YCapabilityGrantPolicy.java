package com.yagay.common.sdk.plugin;

import com.yagay.common.sdk.plugin.YCapabilityProtocol.Token;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Reconciles grants against a trusted observed installation; Android caller verification is host-owned. */
public final class YCapabilityGrantPolicy {
    private static final Pattern PACKAGE=Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(?:[.][a-zA-Z][a-zA-Z0-9_]*)+");
    private static final Pattern SIGNER=Pattern.compile("[0-9a-f]{64}");
    private YCapabilityGrantPolicy() {}

    public record Identity(String packageName,String approvedSigner,long firstInstalledMs) {
        public Identity {
            if (packageName==null || packageName.length()>255 || !PACKAGE.matcher(packageName).matches()
                    || approvedSigner==null || !SIGNER.matcher(approvedSigner).matches() || firstInstalledMs<=0)
                throw new IllegalArgumentException("invalid installed identity");
        }
    }
    public record Revision(Identity identity,long versionCode,long lastUpdatedMs) {
        public Revision {
            Objects.requireNonNull(identity);
            if (versionCode<=0 || lastUpdatedMs<identity.firstInstalledMs())
                throw new IllegalArgumentException("invalid installed revision");
        }
    }
    /** A rejected result may not be persisted or used to authorize a call. */
    public record Decision(boolean accepted,Revision revision,Set<Token> approved) {
        public Decision {
            Objects.requireNonNull(revision);
            approved=accepted?Collections.unmodifiableSet(new HashSet<>(approved)):Collections.emptySet();
        }
    }

    public static Decision reconcile(Decision previous,Revision current,Set<Token> declaredAndSupported) {
        if(previous==null || !previous.accepted() || !previous.revision().identity().equals(current.identity()))
            return new Decision(true,current,Collections.emptySet());
        var old=previous.revision();
        if(current.versionCode()<old.versionCode() || current.lastUpdatedMs()<old.lastUpdatedMs())
            return new Decision(false,current,Collections.emptySet());
        var retained=new HashSet<>(previous.approved());
        retained.retainAll(declaredAndSupported);
        return new Decision(true,current,retained);
    }

    /** current must be looked up from the OS again at the moment of confirmation. */
    public static Decision setApproved(Decision previous,Revision current,Set<Token> declaredAndSupported,
                                      Token requested,boolean approved) {
        if(previous==null || !previous.accepted() || !previous.revision().equals(current)
                || !declaredAndSupported.contains(requested))
            return new Decision(false,current,Collections.emptySet());
        var result=new HashSet<>(previous.approved());
        result.retainAll(declaredAndSupported);
        if(approved)result.add(requested);else result.remove(requested);
        return new Decision(true,current,result);
    }
}
