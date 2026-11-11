#!/usr/bin/env python3
"""Teste SQLite da instrucao de migração, nao substitui teste Room/SQLCipher."""
from pathlib import Path
import re, sqlite3
root=Path(__file__).resolve().parents[2]
db=(root/'app/src/main/java/br/com/psicoagenda/data/AppDatabase.kt').read_text()
entities=(root/'app/src/main/java/br/com/psicoagenda/data/Entities.kt').read_text()
backup=(root/'app/src/main/java/br/com/psicoagenda/backup/BackupManager.kt').read_text()
dao=(root/'app/src/main/java/br/com/psicoagenda/data/AppDao.kt').read_text()
assert 'version = 2' in db
assert '.addMigrations(MIGRATION_1_2)' in db
assert '@ColumnInfo(defaultValue = "\'\'") val fingerprint: String' in entities
assert 'clearPeerBaselines = false' in backup
assert 'clearPeerBaselines = true' in backup
assert 'dao.upsertBaselines(SyncMergeEngine.newBaselines(peer, remote))' in backup
assert 'dao.deleteBaselinesForPeer(peer)' in backup
assert 'DELETE FROM sync_baselines WHERE peerId = :peerId' in dao
sql = re.search(r'db\.execSQL\("([^"\n]+)"\)',db)
assert sql, 'SQL de migração não encontrado'
conn=sqlite3.connect(':memory:')
conn.execute('CREATE TABLE sync_baselines (key TEXT NOT NULL PRIMARY KEY, peerId TEXT NOT NULL, recordType TEXT NOT NULL, recordId TEXT NOT NULL, version INTEGER NOT NULL, syncedAt INTEGER NOT NULL)')
conn.executemany('INSERT INTO sync_baselines VALUES (?,?,?,?,?,?)', [
    ('tablet|patient|a','tablet','patient','a',1,1000),
    ('celular|patient|b','celular','patient','b',2,1200)
])
conn.execute(sql.group(1))
rows=conn.execute('SELECT key,peerId,version,fingerprint FROM sync_baselines ORDER BY key').fetchall()
assert rows == [('celular|patient|b','celular',2,''),('tablet|patient|a','tablet',1,'')],rows
conn.execute('DELETE FROM sync_baselines WHERE peerId = ?',('tablet',))
assert [x[0] for x in conn.execute('SELECT peerId FROM sync_baselines').fetchall()]==['celular']
print('PASSOU: migração SQLite preserva ambas as linhas-base e permite apagar só um par.')
print('Observação: não executa Room nem SQLCipher reais; valida SQL e invariantes estruturais.')
