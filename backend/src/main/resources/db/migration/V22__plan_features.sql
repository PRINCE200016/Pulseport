-- V22: Phase 7 feature flags on subscription plans (D48). A JSON array of PlanFeature codes. Every
-- existing plan gets all features so no gym loses anything; the Platform Admin narrows tiers later.
-- (V20 is reserved for M6.4; V21 is the gym page directions change from a parallel session.)

ALTER TABLE subscription_plans
    ADD COLUMN features JSONB NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT ck_subscription_plans_features CHECK (jsonb_typeof(features) = 'array');

UPDATE subscription_plans
SET features = '["ENQUIRIES","SELF_CHECK_IN","FREEZE","PERSONAL_TRAINING","CLASSES","WORKOUT_PLANS","REFERRALS","STAFF_ATTENDANCE","MONEY_DASHBOARD","WHATSAPP_TOOLS","HEALTH_SYNC"]'::jsonb;
