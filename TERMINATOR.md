# TerminatorPlus AI (fitur pendamping)

Target: Paper 1.21.1, Java 21. Berbasis TerminatorPlus 4.5.1-BETA.
Status: BELUM di-build terhadap Paper dan BELUM diuji di server.

## Build (GitHub Actions)
1. Fork https://github.com/horsenuggets/terminatorplus
2. Di fork: Add file > Upload files, seret isi paket perubahan (folder tetap), Commit.
3. Tab Actions > aktifkan > Compile. Kalau belum jalan, commit ulang satu file.
4. Unduh artifact "TerminatorPlus", ekstrak, ambil TerminatorPlus-4.5.1-BETA.jar.

## Instalasi
Salin .jar ke folder plugins/ server Paper 1.21.1, lalu restart.
Config dibuat di plugins/TerminatorPlus/config.yml (restart setelah mengubah).

## Command (izin: terminatorplus.manage, default OP)
/terminator help | add <nama> | remove <nama> | list | status
/terminator follow <npc> <player> | stop <npc> | come <npc> | release <npc>
Command lama (/bot, /ai, /tplus, /botenvironment) tidak diubah.
Contoh izin non-OP (LuckPerms): /lp user <nama> permission set terminatorplus.manage true

## Perilaku
- Terminator dari /terminator add diam sampai diperintah.
- follow/stop/come mengambil alih dari AI bawaan; release mengembalikannya.
- Membantu dan melindungi hanya berlaku saat mode follow, dan hanya melawan monster.

## Batasan
- Belum bisa membangun jembatan menyeberangi jurang (jurang dihindari).
- Pintu tertutup dianggap dinding; renang hanya lurus ke tujuan.
- Tidak bisa mengikuti ke dunia lain (Nether/End).
- Senjata: pakai fitur bawaan /bot untuk memberi item.

## Sudah diuji
Hanya pencari jalan (dunia tiruan, JDK 21): jalan datar, memutari dinding,
lompat 1 blok, dinding 2 blok, lubang, lava, batas node.
