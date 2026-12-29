-- Drafts can be edited and approved by a person. Approval records a decision; nothing is sent.
ALTER TABLE draft_replies
    ADD COLUMN status      VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'APPROVED')),
    ADD COLUMN updated_at  TIMESTAMPTZ DEFAULT now(),   -- so an older app can still insert drafts
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD COLUMN version     INTEGER     NOT NULL DEFAULT 0;

UPDATE draft_replies SET updated_at = created_at;

ALTER TABLE draft_replies
    ALTER COLUMN updated_at SET NOT NULL,
    ADD CONSTRAINT ck_draft_replies_approval CHECK ((status = 'APPROVED') = (approved_at IS NOT NULL));
