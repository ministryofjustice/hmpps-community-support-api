-- Create the Distance Travelled Tool reference data and submission model

CREATE TABLE IF NOT EXISTS reference_dtt_version (
    id UUID NOT NULL PRIMARY KEY,
    active_from DATE NOT NULL
);

COMMENT ON TABLE reference_dtt_version IS 'Published versions of the Distance Travelled Tool';
COMMENT ON COLUMN reference_dtt_version.id IS 'Unique identifier for the DTT version';
COMMENT ON COLUMN reference_dtt_version.active_from IS 'Date from which this DTT version can be selected';

CREATE TABLE IF NOT EXISTS reference_dtt_question_group (
    id UUID NOT NULL PRIMARY KEY,
    version_id UUID NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    order_number INTEGER NOT NULL,
    CONSTRAINT fk_reference_dtt_question_group_version
        FOREIGN KEY (version_id) REFERENCES reference_dtt_version(id) ON DELETE RESTRICT,
    CONSTRAINT chk_reference_dtt_question_group_order_number
        CHECK (order_number >= 1),
    CONSTRAINT uk_reference_dtt_question_group_version_order
        UNIQUE (version_id, order_number)
);

COMMENT ON TABLE reference_dtt_question_group IS 'Ordered pages or groups of DTT questions';
COMMENT ON COLUMN reference_dtt_question_group.id IS 'Unique identifier for the DTT group';
COMMENT ON COLUMN reference_dtt_question_group.version_id IS 'Foreign key reference to reference_dtt_version.id';
COMMENT ON COLUMN reference_dtt_question_group.title IS 'Title shown for the DTT group';
COMMENT ON COLUMN reference_dtt_question_group.description IS 'Optional description shown for the DTT group';
COMMENT ON COLUMN reference_dtt_question_group.order_number IS 'Display position of the group within the DTT version';

CREATE TABLE IF NOT EXISTS reference_dtt_question (
    id UUID NOT NULL PRIMARY KEY,
    group_id UUID NOT NULL,
    text TEXT NOT NULL,
    hint TEXT,
    error_message TEXT NOT NULL,
    order_number INTEGER NOT NULL,
    answer_type TEXT NOT NULL,
    required BOOLEAN NOT NULL,
    CONSTRAINT fk_reference_dtt_question_group
        FOREIGN KEY (group_id) REFERENCES reference_dtt_question_group(id) ON DELETE RESTRICT,
    CONSTRAINT chk_reference_dtt_question_answer_type
        CHECK (answer_type IN ('CHOICE', 'FREE_TEXT')),
    CONSTRAINT chk_reference_dtt_question_order_number
        CHECK (order_number >= 1),
    CONSTRAINT uk_reference_dtt_question_group_order
        UNIQUE (group_id, order_number)
);

COMMENT ON TABLE reference_dtt_question IS 'Questions published for a DTT version';
COMMENT ON COLUMN reference_dtt_question.id IS 'Unique identifier for the DTT question';
COMMENT ON COLUMN reference_dtt_question.group_id IS 'Foreign key reference to reference_dtt_question_group.id';
COMMENT ON COLUMN reference_dtt_question.text IS 'Question text shown to the user';
COMMENT ON COLUMN reference_dtt_question.hint IS 'Optional hint shown alongside the question';
COMMENT ON COLUMN reference_dtt_question.error_message IS 'Validation message shown when the question is not answered correctly';
COMMENT ON COLUMN reference_dtt_question.order_number IS 'Display position of the question within its group';
COMMENT ON COLUMN reference_dtt_question.answer_type IS 'Answer type: CHOICE or FREE_TEXT';
COMMENT ON COLUMN reference_dtt_question.required IS 'Whether the question must be answered';

CREATE TABLE IF NOT EXISTS reference_dtt_answer_area (
    id UUID NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    CONSTRAINT uk_reference_dtt_answer_area_name UNIQUE (name)
);

COMMENT ON TABLE reference_dtt_answer_area IS 'Areas against which DTT multiple-choice answers are scored';
COMMENT ON COLUMN reference_dtt_answer_area.id IS 'Unique identifier for the DTT answer area';
COMMENT ON COLUMN reference_dtt_answer_area.name IS 'Human-readable name of the DTT answer area';

CREATE TABLE IF NOT EXISTS reference_dtt_question_possible_answer (
    id UUID NOT NULL PRIMARY KEY,
    question_id UUID NOT NULL,
    label TEXT NOT NULL,
    value TEXT NOT NULL,
    order_number INTEGER NOT NULL,
    CONSTRAINT fk_reference_dtt_question_possible_answer_question
        FOREIGN KEY (question_id) REFERENCES reference_dtt_question(id) ON DELETE RESTRICT,
    CONSTRAINT chk_reference_dtt_question_possible_answer_order_number
        CHECK (order_number >= 1),
    CONSTRAINT uk_reference_dtt_question_possible_answer_question_order
        UNIQUE (question_id, order_number),
    CONSTRAINT uk_reference_dtt_question_possible_answer_question_value
        UNIQUE (question_id, value)
);

COMMENT ON TABLE reference_dtt_question_possible_answer IS 'Possible multiple-choice answers for DTT questions';
COMMENT ON COLUMN reference_dtt_question_possible_answer.id IS 'Unique identifier for the possible answer';
COMMENT ON COLUMN reference_dtt_question_possible_answer.question_id IS 'Foreign key reference to reference_dtt_question.id';
COMMENT ON COLUMN reference_dtt_question_possible_answer.label IS 'Answer label shown to the user';
COMMENT ON COLUMN reference_dtt_question_possible_answer.value IS 'Stable stored value for the answer';
COMMENT ON COLUMN reference_dtt_question_possible_answer.order_number IS 'Display position within the question';

CREATE TABLE IF NOT EXISTS reference_dtt_answer_score (
    id UUID NOT NULL PRIMARY KEY,
    possible_answer_id UUID NOT NULL,
    answer_area_id UUID NOT NULL,
    points INTEGER NOT NULL,
    CONSTRAINT fk_reference_dtt_answer_score_possible_answer
        FOREIGN KEY (possible_answer_id) REFERENCES reference_dtt_question_possible_answer(id) ON DELETE RESTRICT,
    CONSTRAINT fk_reference_dtt_answer_score_answer_area
        FOREIGN KEY (answer_area_id) REFERENCES reference_dtt_answer_area(id) ON DELETE RESTRICT,
    CONSTRAINT uk_reference_dtt_answer_score_possible_answer
        UNIQUE (possible_answer_id)
);

COMMENT ON TABLE reference_dtt_answer_score IS 'Scoring awarded by a possible answer in a DTT answer area';
COMMENT ON COLUMN reference_dtt_answer_score.id IS 'Unique identifier for the answer scoring rule';
COMMENT ON COLUMN reference_dtt_answer_score.possible_answer_id IS 'Foreign key reference to reference_dtt_question_possible_answer.id';
COMMENT ON COLUMN reference_dtt_answer_score.answer_area_id IS 'Foreign key reference to reference_dtt_answer_area.id';
COMMENT ON COLUMN reference_dtt_answer_score.points IS 'Points awarded for this answer area';

CREATE TABLE IF NOT EXISTS dtt_submission (
    id UUID NOT NULL PRIMARY KEY,
    referral_id UUID NOT NULL,
    version_id UUID NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by TEXT NOT NULL,
    CONSTRAINT fk_dtt_submission_referral
        FOREIGN KEY (referral_id) REFERENCES referral(id) ON DELETE CASCADE,
    CONSTRAINT fk_dtt_submission_version
        FOREIGN KEY (version_id) REFERENCES reference_dtt_version(id) ON DELETE RESTRICT
);

COMMENT ON TABLE dtt_submission IS 'One completed submission of the Distance Travelled Tool';
COMMENT ON COLUMN dtt_submission.id IS 'Unique identifier for the DTT submission';
COMMENT ON COLUMN dtt_submission.referral_id IS 'Foreign key reference to referral.id';
COMMENT ON COLUMN dtt_submission.version_id IS 'Foreign key reference to reference_dtt_version.id';
COMMENT ON COLUMN dtt_submission.created_at IS 'Timestamp when the DTT submission was created';
COMMENT ON COLUMN dtt_submission.created_by IS 'Username or actor identifier that submitted the DTT';

CREATE TABLE IF NOT EXISTS dtt_submitted_multiple_choice_answer (
    id UUID NOT NULL PRIMARY KEY,
    submission_id UUID NOT NULL,
    question_id UUID NOT NULL,
    possible_answer_id UUID NOT NULL,
    CONSTRAINT fk_dtt_submitted_multiple_choice_answer_submission
        FOREIGN KEY (submission_id) REFERENCES dtt_submission(id) ON DELETE CASCADE,
    CONSTRAINT fk_dtt_submitted_multiple_choice_answer_question
        FOREIGN KEY (question_id) REFERENCES reference_dtt_question(id) ON DELETE RESTRICT,
    CONSTRAINT fk_dtt_submitted_multiple_choice_answer_possible_answer
        FOREIGN KEY (possible_answer_id) REFERENCES reference_dtt_question_possible_answer(id) ON DELETE RESTRICT,
    CONSTRAINT uk_dtt_submitted_multiple_choice_answer_submission_question
        UNIQUE (submission_id, question_id)
);

COMMENT ON TABLE dtt_submitted_multiple_choice_answer IS 'A multiple-choice answer submitted for a DTT question';
COMMENT ON COLUMN dtt_submitted_multiple_choice_answer.id IS 'Unique identifier for the submitted multiple-choice answer';
COMMENT ON COLUMN dtt_submitted_multiple_choice_answer.submission_id IS 'Foreign key reference to dtt_submission.id';
COMMENT ON COLUMN dtt_submitted_multiple_choice_answer.question_id IS 'Foreign key reference to reference_dtt_question.id';
COMMENT ON COLUMN dtt_submitted_multiple_choice_answer.possible_answer_id IS 'Foreign key reference to reference_dtt_question_possible_answer.id';

CREATE TABLE IF NOT EXISTS dtt_submitted_free_text_answer (
    id UUID NOT NULL PRIMARY KEY,
    submission_id UUID NOT NULL,
    question_id UUID NOT NULL,
    free_text TEXT NOT NULL,
    CONSTRAINT fk_dtt_submitted_free_text_answer_submission
        FOREIGN KEY (submission_id) REFERENCES dtt_submission(id) ON DELETE CASCADE,
    CONSTRAINT fk_dtt_submitted_free_text_answer_question
        FOREIGN KEY (question_id) REFERENCES reference_dtt_question(id) ON DELETE RESTRICT,
    CONSTRAINT uk_dtt_submitted_free_text_answer_submission_question
        UNIQUE (submission_id, question_id)
);

COMMENT ON TABLE dtt_submitted_free_text_answer IS 'A free-text answer submitted for an optional DTT question';
COMMENT ON COLUMN dtt_submitted_free_text_answer.id IS 'Unique identifier for the submitted free-text answer';
COMMENT ON COLUMN dtt_submitted_free_text_answer.submission_id IS 'Foreign key reference to dtt_submission.id';
COMMENT ON COLUMN dtt_submitted_free_text_answer.question_id IS 'Foreign key reference to reference_dtt_question.id';
COMMENT ON COLUMN dtt_submitted_free_text_answer.free_text IS 'Free-text response supplied by the user';

CREATE TABLE IF NOT EXISTS dtt_submission_score (
    id UUID NOT NULL PRIMARY KEY,
    submission_id UUID NOT NULL,
    answer_area_id UUID NOT NULL,
    total INTEGER NOT NULL,
    CONSTRAINT fk_dtt_submission_score_submission
        FOREIGN KEY (submission_id) REFERENCES dtt_submission(id) ON DELETE CASCADE,
    CONSTRAINT fk_dtt_submission_score_answer_area
        FOREIGN KEY (answer_area_id) REFERENCES reference_dtt_answer_area(id) ON DELETE RESTRICT,
    CONSTRAINT uk_dtt_submission_score_answer_area
        UNIQUE (submission_id, answer_area_id)
);

COMMENT ON TABLE dtt_submission_score IS 'Point totals for each answer area in a DTT submission';
COMMENT ON COLUMN dtt_submission_score.id IS 'Unique identifier for the DTT submission score';
COMMENT ON COLUMN dtt_submission_score.submission_id IS 'Foreign key reference to dtt_submission.id';
COMMENT ON COLUMN dtt_submission_score.answer_area_id IS 'Foreign key reference to reference_dtt_answer_area.id';
COMMENT ON COLUMN dtt_submission_score.total IS 'Immutable point total for the answer area';
