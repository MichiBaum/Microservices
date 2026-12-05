alter table basic_authentication_attempt
    drop foreign key fk_basic_auth_attempt_jwt,
    drop column jwt_id;

drop table jwt;

create table refresh_token (
    id uuid not null,
    token_hash varchar(64) not null,
    family_id uuid not null,
    user_id varchar(255) not null,
    username varchar(255) not null,
    issued_at_ms bigint not null,
    expires_at datetime(6) not null,
    created_at datetime(6) not null,
    revoked_at datetime(6),
    replaced_by_id uuid,
    primary key (id),
    constraint uk_refresh_token_hash unique (token_hash),
    index idx_refresh_token_user_id (user_id),
    index idx_refresh_token_family_id (family_id),
    index idx_refresh_token_expires_at (expires_at)
);
