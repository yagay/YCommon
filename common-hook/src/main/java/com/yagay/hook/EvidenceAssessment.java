package com.yagay.hook;

/** Conservative summary of observed evidence, not a live health assertion.
 * APPLIED must be explicit feature evidence, never inferred from shared routes. */
public final class EvidenceAssessment {
    private EvidenceAssessment(){}
    public enum Progress {
        UNOBSERVED, MISSING_OBSERVED, DISCOVERY_OBSERVED, MATCHED_OBSERVED,
        REGISTERED_OBSERVED, TRIGGERED_OBSERVED, EFFECT_RECORDED
    }
    public record Summary(Progress progress,boolean errorObserved,boolean isolationObserved,
                          boolean recoveryObserved,boolean blockedObserved) {}
    public static Summary assess(long discovery,long matched,long registered,long triggered,
                                 long applied,long missing,long errors,long isolated,long recovered,long blocked){
        Progress p=applied>0?Progress.EFFECT_RECORDED:
            triggered>0?Progress.TRIGGERED_OBSERVED:
            registered>0?Progress.REGISTERED_OBSERVED:
            matched>0?Progress.MATCHED_OBSERVED:
            discovery>0?Progress.DISCOVERY_OBSERVED:
            missing>0?Progress.MISSING_OBSERVED:Progress.UNOBSERVED;
        return new Summary(p,errors>0,isolated>0,recovered>0,blocked>0);
    }
    public static String describe(Summary s){
        return s.progress().name()+" errorObserved="+s.errorObserved()
            +" isolationObserved="+s.isolationObserved()+" recoveryObserved="+s.recoveryObserved()
            +" blockedObserved="+s.blockedObserved();
    }
}
