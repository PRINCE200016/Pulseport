-- V11: Pulse Buddy templates (M5.2, spec 7.7 buddy_message_templates, 10.2) and the default buddy
-- name Pulsy (D36). Templates are platform-level (no gym_id) and used without any AI call.
-- Placeholders: {buddy} {name} {steps} {sleep} {water} {streak} {days} {workouts} {minutes}.

CREATE TABLE buddy_message_templates (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category VARCHAR(20) NOT NULL CHECK (category IN (
        'LOG_REACTION', 'MORNING', 'COMEBACK', 'STREAK', 'GOAL_HIT', 'LIMIT_REACHED', 'AI_UNAVAILABLE', 'WEEKLY_RECAP'
    )),
    language VARCHAR(12) NOT NULL CHECK (language IN ('HINGLISH', 'HINDI', 'ENGLISH')),
    condition_key VARCHAR(40) NOT NULL DEFAULT 'ANY',
    message_text TEXT NOT NULL CHECK (char_length(message_text) BETWEEN 1 AND 500),
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);

CREATE INDEX idx_buddy_templates_category ON buddy_message_templates (category, language) WHERE is_active;

-- D36: the buddy is called Pulsy unless the member renamed it.
ALTER TABLE member_profiles ALTER COLUMN buddy_name SET DEFAULT 'Pulsy';
UPDATE member_profiles SET buddy_name = 'Pulsy' WHERE buddy_name = 'Buddy';

INSERT INTO buddy_message_templates (category, language, condition_key, message_text) VALUES
-- Log reactions (after every log save)
('LOG_REACTION', 'HINGLISH', 'ANY', 'Done! Log save ho gaya 👍'),
('LOG_REACTION', 'HINGLISH', 'ANY', 'Badhiya, aaj ka log ho gaya! Aise hi chalte raho.'),
('LOG_REACTION', 'HINGLISH', 'ANY', 'Saved! Chhote steps, bade results 💪'),
('LOG_REACTION', 'HINGLISH', 'STEPS_GTE_10000', '{steps} steps! Aaj toh kamaal kar diya 🔥'),
('LOG_REACTION', 'HINGLISH', 'SLEEP_LT_360', 'Saved. Sirf {sleep} ghante ki neend? Aaj thoda jaldi so jaana 😴'),
('LOG_REACTION', 'HINGLISH', 'WORKOUT_LOGGED', '{minutes} min workout done! Body thank you bolegi 💪'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Saved. Nice work today 👍'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Logged! Small steps add up.'),
('LOG_REACTION', 'ENGLISH', 'ANY', 'Done! Keep it rolling 💪'),
('LOG_REACTION', 'ENGLISH', 'STEPS_GTE_10000', '{steps} steps! That''s a big day 🔥'),
('LOG_REACTION', 'ENGLISH', 'SLEEP_LT_360', 'Saved. Only {sleep} h of sleep, so try for an early night today 😴'),
('LOG_REACTION', 'ENGLISH', 'WORKOUT_LOGGED', '{minutes} min workout logged! Your body will thank you 💪'),
('LOG_REACTION', 'HINDI', 'ANY', 'हो गया! आज का लॉग सेव हो गया 👍'),
('LOG_REACTION', 'HINDI', 'ANY', 'बढ़िया, ऐसे ही लगे रहो!'),
('LOG_REACTION', 'HINDI', 'ANY', 'सेव हो गया! छोटे कदम, बड़े नतीजे 💪'),
('LOG_REACTION', 'HINDI', 'STEPS_GTE_10000', '{steps} कदम! आज तो कमाल कर दिया 🔥'),
('LOG_REACTION', 'HINDI', 'SLEEP_LT_360', 'सेव हो गया। सिर्फ़ {sleep} घंटे की नींद? आज थोड़ा जल्दी सो जाना 😴'),
('LOG_REACTION', 'HINDI', 'WORKOUT_LOGGED', '{minutes} मिनट की कसरत पूरी! शरीर शुक्रिया कहेगा 💪'),
-- Morning messages (Home, chosen from yesterday's data)
('MORNING', 'HINGLISH', 'ANY', 'Good morning! {buddy} yahan hai, chalo aaj shuru karte hain ☀️'),
('MORNING', 'HINGLISH', 'ANY', 'Subah ho gayi! Thoda chalna, thoda paani, bas itna.'),
('MORNING', 'HINGLISH', 'YESTERDAY_STEPS_GOAL_MET', 'Kal {steps} steps! Aaj bhi waisa hi karte hain 💪'),
('MORNING', 'HINGLISH', 'YESTERDAY_SLEEP_LT_360', 'Kal raat sirf {sleep} ghante soye. Aaj body ko thoda aaram dena 😴'),
('MORNING', 'HINGLISH', 'YESTERDAY_NOT_LOGGED', 'Kal ka log miss ho gaya, koi baat nahi! Aaj se phir shuru karte hain.'),
('MORNING', 'ENGLISH', 'ANY', 'Good morning! {buddy} here, let''s get moving today ☀️'),
('MORNING', 'ENGLISH', 'ANY', 'Morning! A short walk and some water, that''s a great start.'),
('MORNING', 'ENGLISH', 'YESTERDAY_STEPS_GOAL_MET', '{steps} steps yesterday! Let''s match it today 💪'),
('MORNING', 'ENGLISH', 'YESTERDAY_SLEEP_LT_360', 'Only {sleep} h of sleep last night. Go easy on yourself today 😴'),
('MORNING', 'ENGLISH', 'YESTERDAY_NOT_LOGGED', 'Missed yesterday''s log? No problem, let''s start fresh today.'),
('MORNING', 'HINDI', 'ANY', 'सुप्रभात! {buddy} यहाँ है, चलो आज शुरू करते हैं ☀️'),
('MORNING', 'HINDI', 'ANY', 'सुबह हो गई! थोड़ा चलना, थोड़ा पानी, बस इतना ही।'),
('MORNING', 'HINDI', 'YESTERDAY_STEPS_GOAL_MET', 'कल {steps} कदम! आज भी वैसा ही करते हैं 💪'),
('MORNING', 'HINDI', 'YESTERDAY_SLEEP_LT_360', 'कल रात सिर्फ़ {sleep} घंटे की नींद। आज शरीर को थोड़ा आराम देना 😴'),
('MORNING', 'HINDI', 'YESTERDAY_NOT_LOGGED', 'कल का लॉग छूट गया, कोई बात नहीं! आज से फिर शुरू करते हैं।'),
-- Comeback (no log for two or more days)
('COMEBACK', 'HINGLISH', 'ANY', 'Wapas aa gaye! Aaj sirf 20 minute, bas itna.'),
('COMEBACK', 'HINGLISH', 'ANY', 'Welcome back! Jo din chhoot gaye unki fikar mat karo, aaj se shuru karte hain 💪'),
('COMEBACK', 'ENGLISH', 'ANY', 'You''re back! Just 20 minutes today, that''s all.'),
('COMEBACK', 'ENGLISH', 'ANY', 'Welcome back! Forget the missed days, today is what counts 💪'),
('COMEBACK', 'HINDI', 'ANY', 'वापस आ गए! आज सिर्फ़ 20 मिनट, बस इतना।'),
('COMEBACK', 'HINDI', 'ANY', 'फिर से स्वागत है! छूटे दिनों की फ़िक्र मत करो, आज से शुरू करते हैं 💪'),
-- Streaks (3 days or more)
('STREAK', 'HINGLISH', 'ANY', 'Streak ab {streak} din ka hai 🔥 Ise todna mat!'),
('STREAK', 'HINGLISH', 'STREAK_GTE_7', '{streak} din lagatar! Tum toh machine ho 🔥'),
('STREAK', 'ENGLISH', 'ANY', 'That''s a {streak}-day streak 🔥 Keep it alive!'),
('STREAK', 'ENGLISH', 'STREAK_GTE_7', '{streak} days in a row! You''re unstoppable 🔥'),
('STREAK', 'HINDI', 'ANY', 'लगातार {streak} दिन 🔥 इसे टूटने मत देना!'),
('STREAK', 'HINDI', 'STREAK_GTE_7', '{streak} दिन लगातार! तुम तो कमाल हो 🔥'),
-- Goal hit (today)
('GOAL_HIT', 'HINGLISH', 'ANY', 'Goal poora ho gaya! Waah 🎉'),
('GOAL_HIT', 'HINGLISH', 'STEPS_GOAL', 'Steps goal poora! Aaj {steps} steps ho gaye 🎉'),
('GOAL_HIT', 'HINGLISH', 'SLEEP_GOAL', 'Neend ka goal poora, {sleep} ghante! Body khush hai 😴'),
('GOAL_HIT', 'HINGLISH', 'WATER_GOAL', 'Paani ka goal poora, {water} glass! 💧'),
('GOAL_HIT', 'ENGLISH', 'ANY', 'Goal reached! Nice one 🎉'),
('GOAL_HIT', 'ENGLISH', 'STEPS_GOAL', 'Step goal done! {steps} steps today 🎉'),
('GOAL_HIT', 'ENGLISH', 'SLEEP_GOAL', 'Sleep goal met with {sleep} h. Well rested 😴'),
('GOAL_HIT', 'ENGLISH', 'WATER_GOAL', 'Water goal done, {water} glasses 💧'),
('GOAL_HIT', 'HINDI', 'ANY', 'लक्ष्य पूरा हो गया! वाह 🎉'),
('GOAL_HIT', 'HINDI', 'STEPS_GOAL', 'कदमों का लक्ष्य पूरा! आज {steps} कदम 🎉'),
('GOAL_HIT', 'HINDI', 'SLEEP_GOAL', 'नींद का लक्ष्य पूरा, {sleep} घंटे 😴'),
('GOAL_HIT', 'HINDI', 'WATER_GOAL', 'पानी का लक्ष्य पूरा, {water} गिलास 💧'),
-- Daily Buddy message limit reached
('LIMIT_REACHED', 'HINGLISH', 'ANY', 'Aaj ke liye thak gaya yaar 😅 Quick log se save kar lo, kal milte hain!'),
('LIMIT_REACHED', 'ENGLISH', 'ANY', 'I''m done for today 😅 Use quick log, see you tomorrow!'),
('LIMIT_REACHED', 'HINDI', 'ANY', 'आज के लिए थक गया यार 😅 क्विक लॉग से सेव कर लो, कल मिलते हैं!'),
-- AI provider unavailable (timeout, quota, no key)
('AI_UNAVAILABLE', 'HINGLISH', 'ANY', 'Abhi soch nahi paa raha. Quick log se save kar lo?'),
('AI_UNAVAILABLE', 'ENGLISH', 'ANY', 'Can''t think right now. Want to use quick log instead?'),
('AI_UNAVAILABLE', 'HINDI', 'ANY', 'अभी सोच नहीं पा रहा। क्विक लॉग से सेव कर लो?'),
-- Weekly recap without AI (numbers only)
('WEEKLY_RECAP', 'HINGLISH', 'ANY', 'Pichhle hafte {days} din log kiya: {steps} steps aur {workouts} workouts. Is hafte bhi aise hi chalo!'),
('WEEKLY_RECAP', 'HINGLISH', 'NO_LOGS', 'Pichhle hafte koi log nahi hua. Koi baat nahi, is hafte se shuru karte hain!'),
('WEEKLY_RECAP', 'ENGLISH', 'ANY', 'Last week you logged {days} days: {steps} steps and {workouts} workouts. Let''s keep it going this week!'),
('WEEKLY_RECAP', 'ENGLISH', 'NO_LOGS', 'No logs last week. No problem, let''s start this week!'),
('WEEKLY_RECAP', 'HINDI', 'ANY', 'पिछले हफ़्ते तुमने {days} दिन लॉग किया: {steps} कदम और {workouts} वर्कआउट। इस हफ़्ते भी ऐसे ही चलो!'),
('WEEKLY_RECAP', 'HINDI', 'NO_LOGS', 'पिछले हफ़्ते कोई लॉग नहीं हुआ। कोई बात नहीं, इस हफ़्ते से शुरू करते हैं!');
