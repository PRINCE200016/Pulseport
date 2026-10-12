-- V12: Pulse Buddy template messages (spec 7.x buddy_message_templates, 10.2, M5.2) and the
-- default buddy name Pulsy (D36). Platform-wide master data, not tenant-owned.
-- Placeholders the engine fills: {buddy_name}, {streak}, {days}, {steps}. Never the member's name,
-- phone or email.

CREATE TABLE buddy_message_templates (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category VARCHAR(20) NOT NULL
        CHECK (category IN ('LOG_REACTION', 'MORNING', 'COMEBACK', 'STREAK', 'GOAL_HIT', 'LIMIT_REACHED')),
    language VARCHAR(12) NOT NULL CHECK (language IN ('HINGLISH', 'HINDI', 'ENGLISH')),
    condition_key VARCHAR(40) NOT NULL DEFAULT 'ANY'
        CHECK (condition_key IN ('ANY', 'STEPS_GTE_10000', 'STEPS_LT_3000', 'SLEEP_LT_360', 'SLEEP_GTE_420',
                                 'WATER_GTE_8', 'WORKOUT_DONE')),
    message_text TEXT NOT NULL CHECK (char_length(message_text) BETWEEN 1 AND 500),
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);

CREATE INDEX idx_buddy_templates_pick ON buddy_message_templates (category, language) WHERE is_active;

-- D36: the buddy is called Pulsy unless the member renames it.
ALTER TABLE member_profiles ALTER COLUMN buddy_name SET DEFAULT 'Pulsy';
UPDATE member_profiles SET buddy_name = 'Pulsy' WHERE buddy_name = 'Buddy';

INSERT INTO buddy_message_templates (category, language, condition_key, message_text) VALUES
-- LOG_REACTION
('LOG_REACTION', 'HINGLISH', 'ANY', 'Badhiya! Log ho gaya, aise hi chalte raho.'),
('LOG_REACTION', 'HINGLISH', 'ANY', 'Nice yaar! Ek aur din tracked, consistency hi asli game hai.'),
('LOG_REACTION', 'HINGLISH', 'ANY', 'Saved! Chhote steps, bade results.'),
('LOG_REACTION', 'HINGLISH', 'STEPS_GTE_10000', 'Waah! {steps} steps, aaj to tune road pe aag laga di!'),
('LOG_REACTION', 'HINGLISH', 'STEPS_LT_3000', 'Aaj steps thode kam hain, shaam ko 10 minute ki walk ho jaaye?'),
('LOG_REACTION', 'HINGLISH', 'SLEEP_LT_360', 'Neend thodi kam hui hai. Aaj raat jaldi so jaana, body ko rest chahiye.'),
('LOG_REACTION', 'HINGLISH', 'SLEEP_GTE_420', 'Achhi neend li hai, ab energy full rahegi!'),
('LOG_REACTION', 'HINGLISH', 'WATER_GTE_8', 'Paani poora piya, hydration champion!'),
('LOG_REACTION', 'HINGLISH', 'WORKOUT_DONE', 'Workout done! Mehnat dikh rahi hai, proud of you.'),
('LOG_REACTION', 'HINDI', 'ANY', 'बहुत बढ़िया! आज का हिसाब दर्ज हो गया।'),
('LOG_REACTION', 'HINDI', 'ANY', 'शाबाश! रोज़ थोड़ा-थोड़ा, यही असली जीत है।'),
('LOG_REACTION', 'HINDI', 'ANY', 'सेव हो गया! ऐसे ही लगे रहो।'),
('LOG_REACTION', 'HINDI', 'STEPS_GTE_10000', 'वाह! आज {steps} कदम, कमाल कर दिया!'),
('LOG_REACTION', 'HINDI', 'STEPS_LT_3000', 'आज कदम थोड़े कम हैं, शाम को दस मिनट टहल लो?'),
('LOG_REACTION', 'HINDI', 'SLEEP_LT_360', 'नींद थोड़ी कम हुई है, आज रात जल्दी सो जाना।'),
('LOG_REACTION', 'HINDI', 'SLEEP_GTE_420', 'अच्छी नींद ली है, अब दिन भर ऊर्जा रहेगी!'),
('LOG_REACTION', 'HINDI', 'WATER_GTE_8', 'पूरा पानी पिया, बहुत अच्छे!'),
('LOG_REACTION', 'HINDI', 'WORKOUT_DONE', 'वर्कआउट पूरा! तुम्हारी मेहनत रंग लाएगी।'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Nice! Logged and counted. Keep it rolling.'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Saved! Small steps every day add up.'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Done! Consistency is the real superpower.'),
('LOG_REACTION', 'ENGLISH', 'STEPS_GTE_10000', 'Wow, {steps} steps today. You were on fire!'),
('LOG_REACTION', 'ENGLISH', 'STEPS_LT_3000', 'A quieter day for steps. How about a 10-minute walk this evening?'),
('LOG_REACTION', 'ENGLISH', 'SLEEP_LT_360', 'Sleep was a bit short. Try an early night today, your body will thank you.'),
('LOG_REACTION', 'ENGLISH', 'SLEEP_GTE_420', 'Great sleep! That is fuel for a strong day.'),
('LOG_REACTION', 'ENGLISH', 'WATER_GTE_8', 'Water goal crushed. Hydration hero!'),
('LOG_REACTION', 'ENGLISH', 'WORKOUT_DONE', 'Workout done! The effort shows, proud of you.'),
-- MORNING (conditions look at yesterday)
('MORNING', 'HINGLISH', 'ANY', 'Good morning! {buddy_name} yahan hai. Aaj ka din tera hai, chal shuru karte hain!'),
('MORNING', 'HINGLISH', 'ANY', 'Uth gaye champ? Aaj thoda move karna hai, deal?'),
('MORNING', 'HINGLISH', 'ANY', 'Naya din, naya mauka. Aaj ka pehla log kab daal raha hai?'),
('MORNING', 'HINGLISH', 'STEPS_GTE_10000', 'Kal {steps} steps, superb! Aaj bhi wahi josh rakhna.'),
('MORNING', 'HINGLISH', 'SLEEP_LT_360', 'Kal neend kam hui thi, aaj halka rakhna aur paani zyada peena.'),
('MORNING', 'HINDI', 'ANY', 'सुप्रभात! {buddy_name} आपके साथ है। चलो आज का दिन शानदार बनाएँ!'),
('MORNING', 'HINDI', 'ANY', 'नमस्ते! आज थोड़ा चलना-फिरना ज़रूर करना।'),
('MORNING', 'HINDI', 'ANY', 'नया दिन, नया मौका। आज का पहला लॉग कब?'),
('MORNING', 'HINDI', 'STEPS_GTE_10000', 'कल {steps} कदम, बहुत खूब! आज भी यही जोश रखना।'),
('MORNING', 'HINDI', 'SLEEP_LT_360', 'कल नींद कम हुई थी, आज आराम से और पानी ज़्यादा पीना।'),
('MORNING', 'ENGLISH', 'ANY', 'Good morning! {buddy_name} here. Let us make today count!'),
('MORNING', 'ENGLISH', 'ANY', 'Rise and shine! A little movement today goes a long way.'),
('MORNING', 'ENGLISH', 'ANY', 'New day, new chance. When is your first log coming in?'),
('MORNING', 'ENGLISH', 'STEPS_GTE_10000', 'Yesterday: {steps} steps. Superb! Keep that energy today.'),
('MORNING', 'ENGLISH', 'SLEEP_LT_360', 'Short sleep last night. Take it easy today and drink plenty of water.'),
-- COMEBACK
('COMEBACK', 'HINGLISH', 'ANY', 'Arre, {days} din ho gaye! Koi baat nahi, aaj se phir shuru karte hain.'),
('COMEBACK', 'HINGLISH', 'ANY', 'Miss kiya tujhe! Aaj sirf 10 minute ki walk, bas itna. Deal?'),
('COMEBACK', 'HINGLISH', 'ANY', 'Break ho gaya, chalta hai. Wapas aane ka best din aaj hai!'),
('COMEBACK', 'HINDI', 'ANY', '{days} दिन हो गए! कोई बात नहीं, आज से फिर शुरू करते हैं।'),
('COMEBACK', 'HINDI', 'ANY', 'आपकी याद आई! आज बस दस मिनट टहल लो, इतना काफ़ी है।'),
('COMEBACK', 'HINDI', 'ANY', 'छोटा सा ब्रेक था, चलता है। वापसी के लिए आज सबसे अच्छा दिन है!'),
('COMEBACK', 'ENGLISH', 'ANY', 'It has been {days} days. No worries, today is a great day to restart.'),
('COMEBACK', 'ENGLISH', 'ANY', 'Missed you! Just a 10-minute walk today, that is all. Deal?'),
('COMEBACK', 'ENGLISH', 'ANY', 'Breaks happen. The best day to come back is today!'),
-- STREAK
('STREAK', 'HINGLISH', 'ANY', '{streak} din ki streak! Tu to machine hai yaar.'),
('STREAK', 'HINGLISH', 'ANY', 'Streak {streak} days pe pahunch gayi. Isko todna mat!'),
('STREAK', 'HINGLISH', 'ANY', '{streak} din lagatar! Aise hi chalta reh, champ.'),
('STREAK', 'HINDI', 'ANY', 'लगातार {streak} दिन! आप तो कमाल हो।'),
('STREAK', 'HINDI', 'ANY', '{streak} दिन की स्ट्रीक! इसे टूटने मत देना।'),
('STREAK', 'HINDI', 'ANY', 'वाह, {streak} दिन बिना रुके! ऐसे ही चलते रहो।'),
('STREAK', 'ENGLISH', 'ANY', '{streak}-day streak! You are unstoppable.'),
('STREAK', 'ENGLISH', 'ANY', 'Your streak just hit {streak} days. Do not let it slip!'),
('STREAK', 'ENGLISH', 'ANY', '{streak} days in a row. Seriously impressive!'),
-- GOAL_HIT
('GOAL_HIT', 'HINGLISH', 'ANY', 'Goal hit! Aaj ka target poora, party to banti hai!'),
('GOAL_HIT', 'HINGLISH', 'ANY', 'Target achieved! Dekha, tu kar sakta hai.'),
('GOAL_HIT', 'HINGLISH', 'ANY', 'Goal done! Ab bas kal bhi yahi repeat karna hai.'),
('GOAL_HIT', 'HINDI', 'ANY', 'लक्ष्य पूरा! आज का टारगेट हासिल, शाबाश!'),
('GOAL_HIT', 'HINDI', 'ANY', 'आपने कर दिखाया! आज का लक्ष्य पूरा हुआ।'),
('GOAL_HIT', 'HINDI', 'ANY', 'गोल पूरा! कल भी यही दोहराना है।'),
('GOAL_HIT', 'ENGLISH', 'ANY', 'Goal hit! Today''s target is done, celebrate it!'),
('GOAL_HIT', 'ENGLISH', 'ANY', 'Target achieved. See, you can do it!'),
('GOAL_HIT', 'ENGLISH', 'ANY', 'Goal done! Now let us repeat it tomorrow.'),
-- LIMIT_REACHED (for the AI chat once the daily limit is used up)
('LIMIT_REACHED', 'HINGLISH', 'ANY', 'Aaj ke liye main thoda thak gaya hoon! Quick log form use kar, kal phir baat karte hain.'),
('LIMIT_REACHED', 'HINGLISH', 'ANY', 'Aaj ki baaton ka quota khatam! Log form se entry kar le, kal milte hain.'),
('LIMIT_REACHED', 'HINDI', 'ANY', 'आज के लिए मैं थोड़ा थक गया हूँ! क्विक लॉग फ़ॉर्म इस्तेमाल करें, कल फिर बात करेंगे।'),
('LIMIT_REACHED', 'HINDI', 'ANY', 'आज की बातचीत की सीमा पूरी हो गई। लॉग फ़ॉर्म से एंट्री करें, कल मिलते हैं।'),
('LIMIT_REACHED', 'ENGLISH', 'ANY', 'I am a little tired for today! Use the quick log form and we will chat again tomorrow.'),
('LIMIT_REACHED', 'ENGLISH', 'ANY', 'That is all my chatting for today. Use the log form for now, see you tomorrow!');
