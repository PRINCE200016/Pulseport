-- V38: the post-workout quick log (D91) and the body-part balance (D92).

-- D91: a platform catalogue of exercises, each with the body part it trains (and an optional second one).
-- aliases: other names, lower case, separated by '|', used to match the free-text names of plan exercises.
CREATE TABLE exercises (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    name_hi VARCHAR(80) NOT NULL,
    body_part VARCHAR(12) NOT NULL,
    secondary_part VARCHAR(12),
    aliases VARCHAR(300),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_exercises_name UNIQUE (name),
    CONSTRAINT chk_exercises_body_part CHECK (body_part IN ('CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY')),
    CONSTRAINT chk_exercises_secondary_part CHECK (secondary_part IS NULL
        OR secondary_part IN ('CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY'))
);

INSERT INTO exercises (name, name_hi, body_part, secondary_part, aliases) VALUES
    ('Bench press', 'बेंच प्रेस', 'CHEST', 'ARMS', 'flat bench press|barbell bench press|flat bench|chest press'),
    ('Incline bench press', 'इनक्लाइन बेंच प्रेस', 'CHEST', 'SHOULDERS', 'incline barbell press|incline press'),
    ('Decline bench press', 'डिक्लाइन बेंच प्रेस', 'CHEST', NULL, 'decline press'),
    ('Dumbbell press', 'डंबल प्रेस', 'CHEST', 'ARMS', 'dumbbell bench press|db press|flat dumbbell press'),
    ('Incline dumbbell press', 'इनक्लाइन डंबल प्रेस', 'CHEST', 'SHOULDERS', 'incline db press'),
    ('Chest fly', 'चेस्ट फ्लाई', 'CHEST', NULL, 'dumbbell fly|flyes|flys|dumbbell flyes'),
    ('Cable crossover', 'केबल क्रॉसओवर', 'CHEST', NULL, 'cable fly|cable crossovers'),
    ('Pec deck', 'पेक डेक', 'CHEST', NULL, 'pec fly|machine fly|butterfly'),
    ('Push-up', 'पुश-अप', 'CHEST', 'ARMS', 'pushup|push up|pushups'),
    ('Chest dips', 'चेस्ट डिप्स', 'CHEST', 'ARMS', 'dips|parallel bar dips'),
    ('Deadlift', 'डेडलिफ्ट', 'BACK', 'LEGS', 'conventional deadlift|barbell deadlift'),
    ('Lat pulldown', 'लैट पुलडाउन', 'BACK', 'ARMS', 'pulldown|lat pull down|wide grip pulldown'),
    ('Pull-up', 'पुल-अप', 'BACK', 'ARMS', 'pullup|pull up|chin-up|chin up|chinup'),
    ('Seated cable row', 'सीटेड केबल रो', 'BACK', 'ARMS', 'cable row|seated row|low row'),
    ('Bent-over row', 'बेंट-ओवर रो', 'BACK', 'ARMS', 'barbell row|bent over row|bent over barbell row'),
    ('One-arm dumbbell row', 'वन-आर्म डंबल रो', 'BACK', 'ARMS', 'dumbbell row|single arm row|db row'),
    ('T-bar row', 'टी-बार रो', 'BACK', NULL, 't bar row|tbar row'),
    ('Back extension', 'बैक एक्सटेंशन', 'BACK', 'CORE', 'hyperextension|hyperextensions|back extensions'),
    ('Overhead press', 'ओवरहेड प्रेस', 'SHOULDERS', 'ARMS', 'military press|barbell shoulder press|ohp|standing press'),
    ('Dumbbell shoulder press', 'डंबल शोल्डर प्रेस', 'SHOULDERS', 'ARMS', 'shoulder press|seated dumbbell press|db shoulder press'),
    ('Arnold press', 'आर्नोल्ड प्रेस', 'SHOULDERS', NULL, NULL),
    ('Lateral raise', 'लेटरल रेज़', 'SHOULDERS', NULL, 'side raise|side lateral raise|lateral raises|side raises'),
    ('Front raise', 'फ्रंट रेज़', 'SHOULDERS', NULL, 'front raises'),
    ('Rear delt fly', 'रियर डेल्ट फ्लाई', 'SHOULDERS', 'BACK', 'reverse fly|rear delt raise|reverse pec deck'),
    ('Upright row', 'अपराइट रो', 'SHOULDERS', NULL, 'upright rows'),
    ('Shrugs', 'श्रग्स', 'SHOULDERS', 'BACK', 'shrug|dumbbell shrugs|barbell shrugs'),
    ('Face pull', 'फेस पुल', 'SHOULDERS', 'BACK', 'face pulls'),
    ('Barbell curl', 'बारबेल कर्ल', 'ARMS', NULL, 'biceps curl|bicep curl|curl|barbell curls'),
    ('Dumbbell curl', 'डंबल कर्ल', 'ARMS', NULL, 'dumbbell biceps curl|alternate curl|db curl'),
    ('Hammer curl', 'हैमर कर्ल', 'ARMS', NULL, 'hammer curls'),
    ('Preacher curl', 'प्रीचर कर्ल', 'ARMS', NULL, 'preacher curls|ez bar curl'),
    ('Triceps pushdown', 'ट्राइसेप्स पुशडाउन', 'ARMS', NULL, 'tricep pushdown|rope pushdown|pushdown|cable pushdown'),
    ('Skull crusher', 'स्कल क्रशर', 'ARMS', NULL, 'skull crushers|lying triceps extension'),
    ('Overhead triceps extension', 'ओवरहेड ट्राइसेप्स एक्सटेंशन', 'ARMS', NULL, 'overhead tricep extension|triceps extension'),
    ('Close-grip bench press', 'क्लोज़-ग्रिप बेंच प्रेस', 'ARMS', 'CHEST', 'close grip bench|close grip bench press'),
    ('Bench dips', 'बेंच डिप्स', 'ARMS', NULL, 'triceps dips|tricep dips'),
    ('Squat', 'स्क्वाट', 'LEGS', 'CORE', 'back squat|barbell squat|squats'),
    ('Leg press', 'लेग प्रेस', 'LEGS', NULL, NULL),
    ('Lunges', 'लंजेस', 'LEGS', NULL, 'lunge|walking lunges|dumbbell lunges'),
    ('Leg extension', 'लेग एक्सटेंशन', 'LEGS', NULL, 'leg extensions'),
    ('Leg curl', 'लेग कर्ल', 'LEGS', NULL, 'hamstring curl|lying leg curl|leg curls'),
    ('Romanian deadlift', 'रोमानियन डेडलिफ्ट', 'LEGS', 'BACK', 'rdl|stiff leg deadlift'),
    ('Calf raise', 'काफ रेज़', 'LEGS', NULL, 'calf raises|standing calf raise|seated calf raise'),
    ('Bulgarian split squat', 'बल्गेरियन स्प्लिट स्क्वाट', 'LEGS', NULL, 'split squat|split squats'),
    ('Hip thrust', 'हिप थ्रस्ट', 'LEGS', NULL, 'hip thrusts|glute bridge'),
    ('Goblet squat', 'गॉबलेट स्क्वाट', 'LEGS', NULL, NULL),
    ('Plank', 'प्लैंक', 'CORE', NULL, 'planks|front plank'),
    ('Crunches', 'क्रंचेस', 'CORE', NULL, 'crunch|sit-up|sit ups|situps|abs crunch'),
    ('Leg raise', 'लेग रेज़', 'CORE', NULL, 'leg raises|hanging leg raise|lying leg raise'),
    ('Russian twist', 'रशियन ट्विस्ट', 'CORE', NULL, 'russian twists'),
    ('Mountain climbers', 'माउंटेन क्लाइंबर्स', 'CORE', 'CARDIO', 'mountain climber'),
    ('Bicycle crunch', 'बाइसिकल क्रंच', 'CORE', NULL, 'bicycle crunches'),
    ('Ab wheel rollout', 'एब व्हील रोलआउट', 'CORE', NULL, 'ab roller|ab wheel'),
    ('Side plank', 'साइड प्लैंक', 'CORE', NULL, 'side planks'),
    ('Treadmill', 'ट्रेडमिल', 'CARDIO', 'LEGS', 'running|jogging|treadmill run|treadmill walk|run|walk'),
    ('Stationary bike', 'स्टेशनरी बाइक', 'CARDIO', 'LEGS', 'cycling|cycle|spin bike|exercise bike'),
    ('Elliptical', 'एलिप्टिकल', 'CARDIO', NULL, 'cross trainer|elliptical trainer'),
    ('Rowing machine', 'रोइंग मशीन', 'CARDIO', 'BACK', 'rowing|rower|ergometer'),
    ('Skipping', 'स्किपिंग', 'CARDIO', NULL, 'jump rope|rope skipping|skipping rope'),
    ('Burpees', 'बर्पीज़', 'CARDIO', 'LEGS', 'burpee'),
    ('Stair climber', 'स्टेयर क्लाइंबर', 'CARDIO', 'LEGS', 'stairmaster|stair master|stepper'),
    ('Jumping jacks', 'जंपिंग जैक्स', 'CARDIO', NULL, 'jumping jack|star jumps'),
    ('Stretching', 'स्ट्रेचिंग', 'FLEXIBILITY', NULL, 'stretch|cool down|warm up stretch'),
    ('Yoga', 'योग', 'FLEXIBILITY', 'CORE', 'yoga flow|surya namaskar'),
    ('Foam rolling', 'फोम रोलिंग', 'FLEXIBILITY', NULL, 'foam roller'),
    ('Mobility drills', 'मोबिलिटी ड्रिल्स', 'FLEXIBILITY', NULL, 'mobility|mobility work');

-- D91: a session's effort (1 easy to 5 all out), the body parts it trained (the ones picked plus the
-- parts of its exercises) and its optional exercises with optional sets, reps and weight.
ALTER TABLE workout_logs ADD COLUMN effort SMALLINT;
ALTER TABLE workout_logs ADD CONSTRAINT chk_workout_logs_effort CHECK (effort BETWEEN 1 AND 5);

CREATE TABLE workout_log_body_parts (
    workout_log_id BIGINT NOT NULL REFERENCES workout_logs(id) ON DELETE CASCADE,
    body_part VARCHAR(12) NOT NULL,
    CONSTRAINT pk_workout_log_body_parts PRIMARY KEY (workout_log_id, body_part),
    CONSTRAINT chk_workout_log_body_parts CHECK (body_part IN ('CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY'))
);

CREATE TABLE workout_log_exercises (
    workout_log_id BIGINT NOT NULL REFERENCES workout_logs(id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    exercise_id BIGINT NOT NULL REFERENCES exercises(id),
    sets SMALLINT,
    reps SMALLINT,
    weight_kg NUMERIC(5, 1),
    CONSTRAINT pk_workout_log_exercises PRIMARY KEY (workout_log_id, position),
    CONSTRAINT chk_workout_log_exercises_sets CHECK (sets BETWEEN 1 AND 20),
    CONSTRAINT chk_workout_log_exercises_reps CHECK (reps BETWEEN 1 AND 100),
    CONSTRAINT chk_workout_log_exercises_weight CHECK (weight_kg >= 0 AND weight_kg <= 500)
);
CREATE INDEX idx_workout_log_exercises_exercise ON workout_log_exercises (exercise_id);
