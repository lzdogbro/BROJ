#!/usr/bin/env python3
"""Temporary local-only browser test identities. Never use against a production DB."""
import hashlib, json, os, secrets, subprocess, sys, tempfile, uuid
from urllib.request import urlopen

def sql(statement):
    result = subprocess.run(['docker', 'exec', '-i', 'hoj-mysql', 'sh', '-c',
        'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" hoj'], input=statement, text=True, capture_output=True)
    if result.returncode: raise RuntimeError('Local fixture database operation failed')

if sys.argv[1] == 'create':
    config=json.load(urlopen('http://localhost:6688/api/auth/casdoor/config'))
    if config['data']['enabled']: raise RuntimeError('Local password fixture requires Casdoor disabled; do not change application configuration for this test')
    rows={}
    for role in ['TEACHER','USER','SUPER_ADMIN']:
        uid=uuid.uuid4().hex
        username='ti_test_'+secrets.token_hex(4)
        password=secrets.token_hex(8)
        rows[role]={'uid':uid,'username':username,'password':password}
        # PasswordUtils accepts legacy MD5; generated password exists only in a 0600 temporary file.
        hashed=hashlib.md5(password.encode()).hexdigest()
        sql(f"INSERT INTO user_info(uuid,username,password) VALUES('{uid}','{username}','{hashed}'); INSERT INTO user_role(uid,role_id) SELECT '{uid}',id FROM role WHERE role='default_user'; INSERT INTO ti_role(uid,role) VALUES('{uid}','{role}');")
    fd,path=tempfile.mkstemp(prefix='dogti-e2e-',suffix='.json')
    with os.fdopen(fd,'w') as f:json.dump(rows,f)
    print(path)
elif sys.argv[1] == 'cleanup':
    with open(sys.argv[2]) as f:rows=json.load(f)
    for r in rows.values():
        uid=r['uid']
        if not (len(uid)==32 and all(c in '0123456789abcdef' for c in uid) and r['username'].startswith('ti_test_')):raise RuntimeError('Unexpected fixture identity')
        sql(f"DELETE FROM ti_attempt WHERE uid='{uid}' OR reviewer_uid='{uid}'; DELETE FROM ti_set_user WHERE uid='{uid}' OR set_id IN(SELECT id FROM ti_set WHERE owner_uid='{uid}'); DELETE FROM ti_set WHERE owner_uid='{uid}'; DELETE FROM ti_question WHERE owner_uid='{uid}'; DELETE FROM ti_audit WHERE actor_uid='{uid}'; DELETE FROM ti_role WHERE uid='{uid}'; DELETE FROM session WHERE uid='{uid}'; DELETE FROM user_role WHERE uid='{uid}'; DELETE FROM user_info WHERE uuid='{uid}' AND username LIKE 'ti_test_%';")
    os.remove(sys.argv[2])
    print('Temporary test data removed')
else: raise RuntimeError('Use create or cleanup <file>')
