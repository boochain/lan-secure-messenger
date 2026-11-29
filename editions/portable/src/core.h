/* LAN Secure Messenger — XP edition engine (wire-compatible with v0.5, PROTO 5). */
#ifndef LSM_CORE_H
#define LSM_CORE_H
#include <stdint.h>
#include <stddef.h>

#ifndef LSM_APP_VERSION
#define LSM_APP_VERSION "0.7.7" /* set by tools/set-version.py from VERSION */
#endif
#define FP_LEN 20 /* "XXXX-XXXX-XXXX-XXXX" + NUL */

enum { TRUST_UNKNOWN = 0, TRUST_TRUSTED = 1, TRUST_BLOCKED = 2 };
enum { ST_QUEUED = 0, ST_SENT, ST_DELIVERED, ST_READ, ST_RECEIVED, ST_FAILED, ST_REJECTED };
enum { K_TEXT = 0, K_FILE, K_SYSTEM };
enum { TS_OFFERED = 0, TS_ACTIVE, TS_VERIFYING, TS_DONE, TS_FAILED, TS_REJECTED, TS_CANCELLED };

typedef struct {
    char fp[FP_LEN];
    char name[300];
    uint8_t ed[32]; int has_ed;
    int trust;
    char addr[64];          /* last known dial address ip:port */
    int64_t last_seen_ms;
    int online;             /* runtime */
    int rtt_ms;             /* runtime */
    char app_version[64];   /* runtime */
    int64_t last_announce;  /* runtime mono ms, 0 = never */
    int via_relay;          /* runtime: 1 = the live link goes through the relay server (UI badge 经服务器) */
    int muted;              /* 免打扰: UI shows no notification for this peer (persisted; messages still arrive) */
    char remark[200];       /* 备注名 (local only) */
    char signature[400];    /* 个性签名 (from the peer, CAP_PROFILE) */
    int has_avatar;         /* avatars/<fp>.img present */
    uint32_t caps;          /* last announced capability bits (persisted; picks Ext vs. text fallback offline) */
} lsm_contact;

typedef struct {
    char id[40];            /* uuid text */
    char conv[64];          /* dm:<fp> or group:<uuid> */
    int out;                /* 1 = outgoing */
    char sender_fp[FP_LEN];
    char sender_name[300];
    int kind;
    char *body;             /* UTF-8, malloc */
    int64_t ts_ms;
    int status;
    char file_tid[40];
    char file_name[260];
    uint64_t file_size;
    /* v0.6.1 P1 */
    char reply_to[40];      /* replied-to message id */
    char quote[400];        /* "name：preview" */
    char mentions[512];     /* comma-separated fingerprints */
    int forwarded, pinned, starred, mentions_me; /* v0.6.1 P2 (pinned/starred: this device only) */
    char reactions[400];    /* "fp=emoji;fp=emoji" */
    int edited, recalled;
    /* v0.6.2 */
    int is_poll, poll_multi, poll_closed;
    char *poll_opts;        /* options joined with '\n' (question = body), malloc or NULL */
    char poll_votes[1200];  /* "fp=0,2;fp=1" */
    int64_t expires_ms;
    int route;              /* runtime: 1 = went over the LAN, 2 = via the relay server (status text) */     /* disappearing: deleted at this wall time (0 = never) */
    char file_path[520];
    int unread;
} lsm_msg;

typedef struct {
    uint8_t id[16];
    char name[300];
    char creator_fp[FP_LEN];
    char members[64][FP_LEN]; int nmembers;
    uint8_t key[32];
    int64_t created_ms;
    uint64_t key_epoch;
} lsm_group;

typedef struct {
    uint8_t tid[16];
    char msg_id[40];
    char conv[64];
    char peer_fp[FP_LEN];
    int out;
    char name[260];
    uint64_t size;
    char mime[64];
    uint8_t sha[32];
    int has_group; uint8_t group_id[16];
    char path[520];          /* source path (out) / final path (in) */
    char part[520];
    uint64_t transferred;    /* out: sent offset ; in: written */
    uint64_t credit;         /* out: peer-acked bytes */
    int state;
    char error[256];
    void *fp_handle;         /* FILE* */
    void *hash;              /* sha256_ctx* (in) */
    uint64_t last_prog;
    int64_t offer_ts;
    int64_t last_credit_mono;
    int resumable;           /* peer announced CAP_RESUME: a link loss pauses (state offered) and resumes on reconnect */
    int accepted;            /* in: accepted once, a re-offer is resumed automatically */
    uint64_t resumed_from;   /* offset the last (re)start continued from; 0 = from the beginning */
    int hashing;             /* internal: 1 sender prefix check, 2 receiver re-hash of a restored .part (chunked) */
    uint64_t hash_want, hash_done; void *hctx; uint8_t hpre[32]; int reoffer_pending;
    uint64_t rate_bps, rate_b0; int64_t rate_t0; /* runtime throughput sample (lsm_transfer_status) */
    int sha_retries;         /* receiver: SHA-256 mismatches retried so far (max 3); sender: FileEnd resends while verifying */
    int64_t verify_since;    /* sender: when FileEnd was last sent */
} lsm_transfer;

typedef struct lsm_core lsm_core;

typedef struct {
    const char *data_dir;   /* required, UTF-8 */
    int discovery_port;     /* 0 = 41234 */
    int listen_port;        /* 0 = 41235 */
    int announce_ms;        /* 0 = 3000 */
    const char *announce_targets; /* comma separated host[:port] */
    const char *name;       /* initial display name if none stored */
    int no_discovery;
    int auto_trust;
    const char *bind_lan_ip; /* empty/NULL = any; "auto" = first non-virtual; else IPv4 */
} lsm_opts;

lsm_core *lsm_start(const lsm_opts *o, char *err, size_t errn);
void lsm_stop(lsm_core *c);

/* events: returns 1 and fills buf with a UTF-8 line "kind\tfield..." */
int lsm_poll_event(lsm_core *c, char *buf, size_t n);

/* All state accessors must be bracketed by lock/unlock. */
void lsm_lock(lsm_core *c);
void lsm_unlock(lsm_core *c);
const char *lsm_my_fp(lsm_core *c);
const char *lsm_my_name(lsm_core *c);
int lsm_listen_port(lsm_core *c);
int lsm_contacts(lsm_core *c, lsm_contact **out);
int lsm_groups(lsm_core *c, lsm_group **out);
int lsm_messages(lsm_core *c, lsm_msg **out);
int lsm_transfers(lsm_core *c, lsm_transfer **out);
const char *lsm_download_dir(lsm_core *c);

/* Commands (take the lock internally). Return 0 on success, else fill err (UTF-8). */
int lsm_send_text(lsm_core *c, const char *conv, const char *text, char *msgid_out, char *err);
int lsm_send_file(lsm_core *c, const char *conv, const char *path, char *err);
int lsm_add_addr(lsm_core *c, const char *addr, char *err);
/* Force UDP announce + interface re-enum + reset dial backoffs; emits peer events so UIs refresh. */
int lsm_refresh_peers(lsm_core *c);
/* Foreground / network-change: refresh LAN discovery + nudge a down relay (does not drop a live session). */
int lsm_wake(lsm_core *c);
/* User-facing: drop and immediately re-open the relay session, then refresh peers. */
int lsm_reconnect_server(lsm_core *c);
/* Fill UTF-8 lines: key\tvalue (bytes / paths). Returns bytes written. */
size_t lsm_storage_info(lsm_core *c, char *buf, size_t n);
/* orphans/failed partials + optional clear finished transfer rows. Returns files removed. */
int lsm_cleanup_storage(lsm_core *c, int orphans, int finished_transfers);
int lsm_set_trust(lsm_core *c, const char *fp, int trust, char *err);
/* 免打扰 on/off for a peer (local only, like the Rust core's contact.muted); emits "peer\t<fp>\tmuted\t0|1" */
int lsm_set_muted(lsm_core *c, const char *fp, int muted, char *err);
/* 诊断 (diagnostics) snapshot as "key\tvalue..." lines (same facts as the WinUI 诊断 page: listen/discovery sockets,
   interfaces, relay, per-peer link state). Writes at most n-1 bytes + NUL into buf; returns the full length. Takes the lock. */
size_t lsm_diagnostics(lsm_core *c, char *buf, size_t n);
/* Encrypted backup, same file format as the Rust edition (LSMBAK02, Argon2id + ChaCha20-Poly1305).
 * Export: identity, contacts, manual addresses, display name. Import writes into data_dir (the core must NOT be
 * running on it; restart afterwards). fp_out (FP_LEN, may be NULL) receives the restored identity fingerprint. */
int lsm_backup_export(lsm_core *c, const char *password, const char *path, char *err);
int lsm_backup_export_locked(lsm_core *c, const char *password, const char *path, char *err);
int lsm_backup_import(const char *data_dir, const char *password, const char *path, char *err, char *fp_out);
int lsm_pin_offer(lsm_core *c, char pin_out[8]);
int lsm_pin_pair(lsm_core *c, const char *fp, const char *pin, char *err); /* async: event pin_result */
int lsm_group_create(lsm_core *c, const char *name, const char **fps, int n, char *gid_out, char *err);
int lsm_group_invite(lsm_core *c, const char *gid, const char **fps, int n, char *err);
int lsm_group_remove(lsm_core *c, const char *gid, const char *fp, char *err);
int lsm_group_leave(lsm_core *c, const char *gid, char *err);
int lsm_mark_read(lsm_core *c, const char *conv);
int lsm_mark_unread(lsm_core *c, const char *conv); /* local badge only; last message in conv */
/* avatar initials, shared rule (WinUI Fmt.Initials, Android initials()): CJK first -> 1 char; Latin -> up to 2 Latin
 * word initials, never mixed with CJK; else the first code point. out gets UTF-8, NUL-terminated (needs 8 bytes). */
void lsm_initials(const char *name, char out[8]);
int lsm_clear_conversation(lsm_core *c, const char *conv); /* this device only; returns count removed */
int lsm_delete_message(lsm_core *c, const char *id);   /* this device only; tombstoned; emits "msg_delete\t<id>\t<conv>" */
int lsm_set_name(lsm_core *c, const char *name);
int lsm_transfer_cancel(lsm_core *c, const char *tid, char *err);
/* One-line Chinese stage text for UIs (call with the core locked): stage · pct · speed · done/total · ETA · path.
 * Stages: 等待对方接受 / 连接中断，等待重连 / 计算校验 / 核对已收部分 / 传输中 / 续传中 / 校验中 / 完成 / 失败：原因 / 已拒收 / 已取消. */
void lsm_transfer_status(lsm_core *c, lsm_transfer *t, char *out, size_t n);
int lsm_drop_links(lsm_core *c);
/* optional relay server (off by default). Settings persist sealed in relay.dat. Events:
 *   "relay\t<off|connecting|online|auth_failed|error>\t<detail>"   relay connection state (UI indicator)
 *   "relay_peer\t<fp>\t<join|leave>\t<name>"                      peer seen on the relay
 *   "peer\t<fp>\tpath\t<direct|relay>"                           live link path changed (badge) */
int lsm_relay_set(lsm_core *c, int enabled, const char *host, int port, const char *pass, char *err);
/* the passphrase is write-only: lsm_relay_set takes it (NULL = keep, "" = clear); reads only report *has_pass */
int lsm_relay_get(lsm_core *c, int *enabled, char *host, size_t hn, int *port, int *has_pass);
const char *lsm_relay_status(lsm_core *c, char *detail, size_t dn); /* call under lsm_lock */
int lsm_relay_peers(lsm_core *c); /* test hook: abort all TCP links without Bye */

/* ---- v0.6.1 个人主页 / 消息历史 (same semantics as the Rust core) ---- */
enum { LSM_T_TEXT=0, LSM_T_IMAGE=1, LSM_T_FILE=2, LSM_T_STICKER=3 };
typedef struct {
    const char *query;     /* full-text, case-insensitive (ASCII), CJK substring; NULL/"" = any */
    const char *convs;     /* comma-separated conversation ids; NULL/"" = all */
    int64_t from_ms, to_ms;/* [from, to); 0 = open */
    int types;             /* bitmask 1<<LSM_T_*; 0 = all */
    int direction;         /* 0 both, 1 received, 2 sent */
    int statuses;          /* bitmask 1<<ST_*; 0 = all */
    int offset, limit;     /* pagination over newest-first matches */
} lsm_hq;
int lsm_history_query(lsm_core *c, const lsm_hq *q, int *idx, int max, int *total); /* locked; idx into lsm_messages() */
int lsm_history_match(const lsm_msg *m, const lsm_hq *q);
int lsm_message_index(lsm_core *c, const char *id); /* locked */
int lsm_msg_type(const lsm_msg *m);                 /* LSM_T_* or -1 for system rows */
int lsm_is_sticker_name(const char *name);
int lsm_set_profile(lsm_core *c, const char *signature, const char *avatar_path, char *err); /* NULL = keep; avatar "" = remove; <= 48 KB */
const char *lsm_my_signature(lsm_core *c);          /* locked */
int lsm_avatar_path(lsm_core *c, const char *fp, char *out, size_t n); /* fp NULL = me; returns 1 if the file exists */
int lsm_set_remark(lsm_core *c, const char *fp, const char *remark);
const char *lsm_display_name(const lsm_contact *k); /* remark or nickname */

/* ---- v0.6.1 P1: reply / mention / react / edit / recall (CAP_EXT) ---- */
int lsm_send_text2(lsm_core *c, const char *conv, const char *text, const char *reply_to, const char *mentions_csv, char *msgid_out, char *err);
int lsm_react(lsm_core *c, const char *id, const char *emoji, char *err);   /* same emoji again = remove */
int lsm_edit_message(lsm_core *c, const char *id, const char *body, char *err);  /* own text, within 24 h */
int lsm_recall_message(lsm_core *c, const char *id, char *err);
/* v0.6.1 P2: pinned chats, drafts (sealed on disk), message flags, typing, forward */
int  lsm_set_conv_pinned(lsm_core *c, const char *conv, int on);
int  lsm_conv_pinned(lsm_core *c, const char *conv);
int  lsm_set_draft(lsm_core *c, const char *conv, const char *text);       /* "" clears */
int  lsm_get_draft(lsm_core *c, const char *conv, char *out, size_t n);    /* 1 if one exists */
int  lsm_set_msg_flags(lsm_core *c, const char *id, int pinned, int starred, char *err); /* -1 = keep */
int  lsm_send_typing(lsm_core *c, const char *conv);                       /* throttled 3 s; online CAP_EXT peers only */
int  lsm_forward(lsm_core *c, const char *id, const char *conv, char *msgid_out, char *err);
/* events: "typing\t<conv>\t<fp>\t<name>" */
/* P2 UI helpers, caller holds lsm_lock: flagged messages newest first (which: 1 pinned, 2 starred, 3 either);
 * @mention candidates for a group; fingerprints whose "@name" occurs in text (comma separated) */
int  lsm_flagged(lsm_core *c, const char *conv, int which, int *idx, int max);
int  lsm_mention_candidates(lsm_core *c, const char *conv, char names[][128], char fps[][FP_LEN], int max);
void lsm_mentions_in(lsm_core *c, const char *conv, const char *text, char *csv, size_t n);
/* v0.6.2: polls, chat folders + archive (local), disappearing messages — same Ext ops as lan-core engine/v062.rs */
int  lsm_send_poll(lsm_core *c, const char *conv, const char *question, const char *opts_nl, int multi, char *msgid_out, char *err);
int  lsm_vote_poll(lsm_core *c, const char *id, const int *choices, int n, char *err);
int  lsm_close_poll(lsm_core *c, const char *id, char *err);
int  lsm_poll_counts(lsm_core *c, const lsm_msg *m, int *counts, int max, int *mine, int *voters); /* caller holds lsm_lock; returns option count */
int  lsm_set_conv_archived(lsm_core *c, const char *conv, int on);
int  lsm_conv_archived(lsm_core *c, const char *conv);              /* caller holds lsm_lock */
int  lsm_set_conv_folders(lsm_core *c, const char *conv, const char *csv); /* folder names, comma separated */
int  lsm_conv_folders(lsm_core *c, const char *conv, char *csv, size_t n); /* caller holds lsm_lock */
int  lsm_folder_names(lsm_core *c, char names[][64], int max);       /* caller holds lsm_lock; sorted, unique */
int  lsm_set_disappearing(lsm_core *c, const char *conv, int secs, char *err); /* 0,30,300,3600,86400,604800 */
int  lsm_conv_ttl(lsm_core *c, const char *conv);                    /* caller holds lsm_lock */
void lsm_ttl_label(int secs, char *out, size_t n);
#define LSM_FILTER_ARCHIVED "\x01"
int  lsm_conv_visible(lsm_core *c, const char *conv, const char *filter); /* caller holds lsm_lock */
int  lsm_archived_count(lsm_core *c);                                     /* caller holds lsm_lock */
int  lsm_poll_option(const lsm_msg *m, int idx, char *out, size_t n);
int  lsm_my_vote(lsm_core *c, const lsm_msg *m, int idx);                 /* caller holds lsm_lock */
int  lsm_vote_toggle(lsm_core *c, const char *id, int idx, char *err);   /* single: select/clear; multi: toggle */
/* P1 UI helpers */
int  lsm_voice_secs(const char *name);                 /* -1 unless "lsm-voice-<N>s-…" */
void lsm_voice_name(int secs, const char *ext, char *out, size_t n);
int  lsm_can_modify(lsm_core *c, const lsm_msg *m);    /* own text, not recalled, < 24 h */
int  lsm_my_reaction(lsm_core *c, const lsm_msg *m, char *emoji, size_t n);
void lsm_reaction_summary(const lsm_msg *m, char *out, size_t n);
const char *lsm_display_body(const lsm_msg *m, char *buf, size_t n);

/* helpers */
void lsm_uuid_str(const uint8_t u[16], char out[37]);
int lsm_uuid_parse(const char *s, uint8_t u[16]);
const char *lsm_resolve_peer(lsm_core *c, const char *q); /* by fp prefix or name (locked inside) */
const char *lsm_resolve_group(lsm_core *c, const char *q, char out[37]);
/* host firewall: plan only looks (0 = not enabled -> msg, nothing to do; 1 = enabled -> cmd); apply runs cmd after the user said yes */
int lsm_firewall_plan(const char *exe_path_utf8, char *cmd, size_t cn, char *msg, size_t mn);
int lsm_firewall_apply(const char *cmd, char *report, size_t n);
/* v0.6.1 UX (ux.c) */
void lsm_fmt_size(uint64_t b, char *out, size_t n);
void lsm_fmt_dur(int64_t secs, char *out, size_t n);
int lsm_file_preview(lsm_core *c, const char *conv, const char *path, char *out, size_t n); /* takes the lock */
void lsm_transfer_eta(lsm_transfer *t, char *out, size_t n);            /* lock held */
const char *lsm_status_text(lsm_core *c, const lsm_msg *m);              /* lock held; "" for incoming */
int lsm_can_resend(const lsm_msg *m);
int lsm_resend(lsm_core *c, const char *id, char *newid, char *err);    /* takes the lock */
int lsm_last_editable(lsm_core *c, const char *conv, char *id_out);     /* lock held */
int lsm_fuzzy(const char *hay, const char *q);
int lsm_my_uri(lsm_core *c, char *out, size_t n);                       /* takes the lock */
int lsm_add_uri(lsm_core *c, const char *uri, char *err);               /* takes the lock */
int lsm_apply_uri(lsm_core *c, const char *uri, char *err);             /* add / relay / pair */
int lsm_acct_normalize_rk(const char *in, char *out, size_t n);
void lsm_acct_generate_rk(char *out, size_t n);
int lsm_acct_lookup(const char *rk, char *out, size_t n);
int lsm_acct_parse_kind(const char *uri); /* 1=add 2=relay 3=pair */
int lsm_first_run_done(lsm_core *c);
const char *lsm_account_mode(lsm_core *c);
int lsm_has_recovery_key(lsm_core *c);
int lsm_reveal_recovery_key(lsm_core *c, char *out, size_t n);
int lsm_complete_first_run(lsm_core *c, const char *name, const char *mode, const char *restore_key, char *err);
/* Account mode: connect this relay, then register or log in with a username and password.
 * Returns 0 only after the server accepts. err is a short Chinese message. */
int lsm_account_sign_in(lsm_core *c, const char *host, int port, const char *net_pass, const char *user, const char *pass, int reg, char *err);
int lsm_account_user(lsm_core *c, char *out, size_t n);
int lsm_account_change_password(lsm_core *c, const char *oldp, const char *newp, char *err);
int lsm_account_setup(lsm_core *c, char *rk_out, size_t n, char *err);
int lsm_set_account_mode(lsm_core *c, const char *mode, char *rk_out, size_t n, char *err);
int lsm_relay_uri(lsm_core *c, char *out, size_t n);
int lsm_account_pair_uri(lsm_core *c, char *uri_out, size_t n, char *err);
/* Linked devices on the relay (Signal Settings > Linked devices). op 0 lists, op 2 unlinks every device except this one. */
int lsm_account_devices(lsm_core *c, int op, char *out, size_t n);
/* Ask the relay for identity.bak.prev and import it when it arrives. Does not delete the live backup. */
int lsm_account_pull_prev(lsm_core *c, char *out, size_t n);
int lsm_uri_from_file(const char *path, char *out, size_t n);           /* text file or zbarimg */
int lsm_qr(const char *text, uint8_t *out);                             /* out[177*177]; returns side, 0 = error */
#endif
