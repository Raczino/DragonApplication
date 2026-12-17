CREATE TABLE subscription_history (
    id                   BIGSERIAL PRIMARY KEY,
    user_id              BIGINT NOT NULL,
    subscription_plan_id BIGINT NOT NULL REFERENCES subscription_plan(id),
    start_date           TIMESTAMP WITH TIME ZONE NOT NULL,
    end_date             TIMESTAMP WITH TIME ZONE NOT NULL,
    archived_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_subscription_history_user_id ON subscription_history (user_id);
