package com.pulseport.staffbuddy;

import com.pulseport.member.BuddyLanguage;
import com.pulseport.security.Role;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ActionItem;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Template answers over the computed figures (D38): the daily brief and the quick questions. No AI call,
 * so they work without a key, without consent and without using any quota.
 */
final class StaffBuddyTemplates {

    /** A template answer: the text and the buttons to show. */
    record Answer(String text, List<ActionItem> actions) {}

    private StaffBuddyTemplates() {}

    static Answer answer(StaffBuddyIntent intent, StaffBuddyFacts.Facts f, BuddyLanguage language) {
        Lang l = new Lang(language);
        return switch (intent) {
            case TODAY -> f.role() == Role.PLATFORM_ADMIN ? platformToday(f, l) : gymToday(f, l);
            case BRANCHES -> branches(f, l);
            case CALL_LIST -> callList(f, l);
            case GYMS_ATTENTION -> gymsAttention(f, l);
            case REVENUE -> revenue(f, l);
        };
    }

    private static Answer gymToday(StaffBuddyFacts.Facts f, Lang l) {
        long approvals = num(f, "pending_approvals");
        long dueToday = num(f, "renewals_due_today");
        long dueWeek = num(f, "renewals_due_this_week");
        long inactive = num(f, "members_inactive_7_days");
        long logged = num(f, "members_logged_today");
        String summary = l.t(
                "Today at %s: %s approvals waiting, %s renewals due today (%s this week), %s members inactive for 7+ days, %s logged today.",
                "आज %s में: %s मंज़ूरी बाकी, आज %s रिन्यूअल (इस हफ़्ते %s), %s सदस्य 7+ दिन से निष्क्रिय, आज %s ने लॉग किया।",
                "Aaj %s mein: %s approvals pending, aaj %s renewals (is hafte %s), %s members 7+ din se inactive, aaj %s ne log kiya.")
                .formatted(f.scopeName(), l.n(approvals), l.n(dueToday), l.n(dueWeek), l.n(inactive), l.n(logged));
        String next;
        List<ActionItem> actions = new ArrayList<>();
        if (approvals > 0) {
            next = l.t("Start with the approvals.", "मंज़ूरियों से शुरू करें।", "Approvals se shuru karo.");
        } else if (dueToday > 0) {
            next = l.t("Start with today's renewals.", "आज के रिन्यूअल से शुरू करें।", "Aaj ke renewals se shuru karo.");
        } else if (inactive > 0) {
            next = l.t("A few calls to inactive members would help.", "निष्क्रिय सदस्यों को कुछ कॉल मदद करेंगे।",
                    "Inactive members ko kuch calls kar lo.");
        } else {
            next = l.t("All clear: a good day for an announcement.", "सब ठीक है: घोषणा के लिए अच्छा दिन।",
                    "Sab clear hai: announcement ke liye accha din.");
        }
        add(actions, f, StaffBuddyAction.APPROVALS);
        add(actions, f, StaffBuddyAction.RENEWALS);
        add(actions, f, StaffBuddyAction.INACTIVE_MEMBERS);
        if (actions.isEmpty()) {
            actions.add(new ActionItem(StaffBuddyAction.NEW_ANNOUNCEMENT, null));
        }
        return new Answer(summary + " " + next, actions);
    }

    private static Answer platformToday(StaffBuddyFacts.Facts f, Lang l) {
        long requests = num(f, "gym_requests_pending");
        long renewals = num(f, "gym_renewals_due_in_15_days");
        long grace = num(f, "gyms_in_grace");
        long blocked = num(f, "gyms_blocked");
        long inactive = num(f, "inactive_gyms_14_days");
        String summary = l.t(
                "On PulsePort: %s gym requests waiting, %s renewals due in 15 days, %s gyms in grace, %s blocked, %s gyms with no logins for 14 days.",
                "PulsePort पर: %s जिम अनुरोध बाकी, 15 दिनों में %s रिन्यूअल, %s जिम ग्रेस में, %s ब्लॉक, %s जिम में 14 दिनों से कोई लॉगिन नहीं।",
                "PulsePort par: %s gym requests pending, 15 din mein %s renewals, %s gyms grace mein, %s blocked, %s gyms mein 14 din se koi login nahi.")
                .formatted(l.n(requests), l.n(renewals), l.n(grace), l.n(blocked), l.n(inactive));
        String next = requests > 0 ? l.t("Start with the gym requests.", "जिम अनुरोधों से शुरू करें।", "Gym requests se shuru karo.")
                : grace > 0 ? l.t("Follow up with the gyms in grace before they are blocked.", "ब्लॉक होने से पहले ग्रेस वाले जिम से बात करें।",
                        "Block hone se pehle grace wale gyms se baat kar lo.")
                : l.t("Nothing urgent today.", "आज कुछ ज़रूरी नहीं।", "Aaj kuch urgent nahi.");
        List<ActionItem> actions = new ArrayList<>();
        add(actions, f, StaffBuddyAction.GYM_REQUESTS);
        add(actions, f, StaffBuddyAction.GRACE_GYMS);
        add(actions, f, StaffBuddyAction.PLATFORM_RENEWALS);
        add(actions, f, StaffBuddyAction.INACTIVE_GYMS);
        return new Answer(summary + " " + next, actions.size() > 3 ? actions.subList(0, 3) : actions);
    }

    @SuppressWarnings("unchecked")
    private static Answer branches(StaffBuddyFacts.Facts f, Lang l) {
        if (f.branches().isEmpty()) {
            return new Answer(l.t("Choose All branches to compare them.", "तुलना के लिए सभी ब्रांच चुनें।",
                    "Compare karne ke liye All branches chuno."), List.of(new ActionItem(StaffBuddyAction.BRANCHES, null)));
        }
        StringBuilder text = new StringBuilder();
        String busiest = null;
        long best = -1;
        for (Map.Entry<String, Map<String, Object>> e : f.branches().entrySet()) {
            Map<String, Object> r = e.getValue();
            long logged = ((Number) r.get("logged_today")).longValue();
            if (logged > best) {
                best = logged;
                busiest = e.getKey();
            }
            text.append(l.t("%s: %s active, %s waiting, %s renewals this week, %s logged today. ",
                    "%s: %s सक्रिय, %s बाकी, इस हफ़्ते %s रिन्यूअल, आज %s ने लॉग किया। ",
                    "%s: %s active, %s pending, is hafte %s renewals, aaj %s ne log kiya. ").formatted(e.getKey(),
                    l.n(((Number) r.get("active_members")).longValue()), l.n(((Number) r.get("pending_approvals")).longValue()),
                    l.n(((Number) r.get("renewals_due_this_week")).longValue()), l.n(logged)));
        }
        if (f.branches().size() > 1 && best > 0) {
            text.append(l.t("Most active today: %s.", "आज सबसे सक्रिय: %s।", "Aaj sabse active: %s.").formatted(busiest));
        }
        return new Answer(text.toString().strip(), List.of(new ActionItem(StaffBuddyAction.BRANCHES, null),
                new ActionItem(StaffBuddyAction.REPORTS, null)));
    }

    private static Answer callList(StaffBuddyFacts.Facts f, Lang l) {
        long inactive = num(f, "members_inactive_7_days");
        long dueWeek = num(f, "renewals_due_this_week");
        String text = l.t(
                "%s members have not logged or visited for 7+ days, and %s memberships end this week. A short friendly call helps most; open the lists to see who.",
                "%s सदस्यों ने 7+ दिनों से लॉग या विज़िट नहीं किया, और इस हफ़्ते %s सदस्यता खत्म हो रही हैं। एक छोटी, दोस्ताना कॉल सबसे ज़्यादा मदद करती है; कौन हैं, यह सूची में देखें।",
                "%s members ne 7+ din se log ya visit nahi kiya, aur is hafte %s memberships khatam ho rahi hain. Ek chhoti friendly call sabse zyada help karti hai; list mein dekho kaun hain.")
                .formatted(l.n(inactive), l.n(dueWeek));
        List<ActionItem> actions = new ArrayList<>();
        actions.add(new ActionItem(StaffBuddyAction.INACTIVE_MEMBERS, inactive));
        actions.add(new ActionItem(StaffBuddyAction.RENEWALS, dueWeek));
        return new Answer(text, actions);
    }

    private static Answer gymsAttention(StaffBuddyFacts.Facts f, Lang l) {
        @SuppressWarnings("unchecked")
        List<String> names = (List<String>) f.figures().getOrDefault("inactive_gym_names", List.of());
        String text = l.t(
                "%s gyms are in grace and %s are blocked; %s renew within 15 days; %s had no logins for 14 days%s.",
                "%s जिम ग्रेस में हैं और %s ब्लॉक; 15 दिनों में %s का रिन्यूअल; %s में 14 दिनों से कोई लॉगिन नहीं%s।",
                "%s gyms grace mein hain aur %s blocked; 15 din mein %s ka renewal; %s mein 14 din se koi login nahi%s.")
                .formatted(l.n(num(f, "gyms_in_grace")), l.n(num(f, "gyms_blocked")), l.n(num(f, "gym_renewals_due_in_15_days")),
                        l.n(num(f, "inactive_gyms_14_days")), names.isEmpty() ? "" : " (" + String.join(", ", names.subList(0, Math.min(3, names.size()))) + ")");
        List<ActionItem> actions = new ArrayList<>();
        add(actions, f, StaffBuddyAction.GRACE_GYMS);
        add(actions, f, StaffBuddyAction.PLATFORM_RENEWALS);
        add(actions, f, StaffBuddyAction.INACTIVE_GYMS);
        add(actions, f, StaffBuddyAction.BLOCKED_GYMS);
        return new Answer(text, actions.size() > 3 ? actions.subList(0, 3) : actions);
    }

    private static Answer revenue(StaffBuddyFacts.Facts f, Lang l) {
        String byMonth = String.valueOf(f.figures().getOrDefault("revenue_by_month_inr", ""));
        String bestMonth = null;
        long best = 0;
        for (String part : byMonth.split(",\\s*")) {
            String[] kv = part.split(":");
            if (kv.length == 2) {
                long amount = new java.math.BigDecimal(kv[1]).longValue();
                if (amount > best) {
                    best = amount;
                    bestMonth = kv[0];
                }
            }
        }
        String text = l.t("Recorded this month: ₹%s; this year: ₹%s.", "इस महीने दर्ज: ₹%s; इस साल: ₹%s।",
                "Is mahine record hua: ₹%s; is saal: ₹%s.").formatted(l.money(f.figures().get("revenue_this_month_inr")),
                l.money(f.figures().get("revenue_this_year_inr")));
        if (bestMonth != null) {
            text += " " + l.t("Best of the last 12 months: %s (₹%s).", "पिछले 12 महीनों में सबसे अच्छा: %s (₹%s)।",
                    "Pichhle 12 mahino mein best: %s (₹%s).").formatted(bestMonth, l.n(best));
        }
        return new Answer(text, List.of(new ActionItem(StaffBuddyAction.PLATFORM_RENEWALS, num(f, "gym_renewals_due_in_15_days"))));
    }

    private static void add(List<ActionItem> actions, StaffBuddyFacts.Facts f, StaffBuddyAction action) {
        long count = f.count(action);
        if (count > 0) {
            actions.add(new ActionItem(action, count));
        }
    }

    private static long num(StaffBuddyFacts.Facts f, String key) {
        Object value = f.figures().get(key);
        return value instanceof Number n ? n.longValue() : 0;
    }

    /** Picks the text for the language and formats numbers with Indian grouping. */
    private record Lang(BuddyLanguage language) {
        String t(String english, String hindi, String hinglish) {
            return switch (language == null ? BuddyLanguage.ENGLISH : language) {
                case ENGLISH -> english;
                case HINDI -> hindi;
                case HINGLISH -> hinglish;
            };
        }

        String n(long value) {
            return NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(value);
        }

        String money(Object value) {
            return value == null ? "0" : NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
                    .format(new java.math.BigDecimal(String.valueOf(value)));
        }
    }
}
