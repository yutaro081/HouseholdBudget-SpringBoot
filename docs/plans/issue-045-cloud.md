# issue 045：クラウドに置いて、Tailscale で自分だけが使う

全体の位置づけは [実行計画書](execution-plan.md) を見てください。この文書は、[issue 045](../issues/045-本番と開発のデータベースを分ける.md) の手順書です。

> **状態（2026年12月11日）**：段階 A は ☐ 未着手。面接は 12 月 21 日。段階 B は面接のあと。

- ブランチ：`feature/issue-045-cloud`。
- **IP アドレス、サーバーやパソコンの名前、tailnet の名前、パスワード、Tailscale の鍵は、どこにも書かない**（この手順書の `（…）` は、自分の値に読みかえる）。
- 要件定義書は変えない（Tailscale の通り道からだけ開けるので、インターネットへの公開に当たらない）。
- アプリのコードは変えない。
- 「本人」はあなた、「Claude」は Claude Code。**Oracle・Tailscale の画面の操作と、パスワードや鍵を入力する作業は本人。**

## 1. 段階 A の全体（`demo` のデータだけのクラウド）

| 手順 | すること | だれ | 目安 |
|---|---|---|---|
| A-1 | Tailscale の鍵と、予備の SSH の鍵を用意する | 本人 | 10 分 |
| A-2 | Oracle Cloud でネットワークを作り、外から入る規則を全部消す | 本人 | 20 分 |
| A-3 | サーバーを作る（空きがなければ、ここで時間がかかる） | 本人 | 15 分〜数日 |
| A-4 | Tailscale でつながることと、外から開けないことを確かめる | 本人と Claude | 20 分 |
| A-5 | サーバーの中の防火壁と時刻を直す | Claude | 10 分 |
| A-6 | MySQL 9.7 を入れる | Claude と本人 | 30 分 |
| A-7 | Java 25 とアプリを入れて、自動で動くようにする | Claude と本人 | 30 分 |
| A-8 | `demo` のデータだけを移す | 本人と Claude | 30 分 |
| A-9 | iPad から開けることと、再起動しても動くことを確かめる | 本人と Claude | 30 分 |
| A-10 | 面接の手順（`ipad-demo.md`）に、クラウドで見せる形を足す | Claude | 20 分 |

1 つの手順が終わったら、止まって確認する。

**守ること（どの手順でも）**

- Oracle の画面の「外から入る規則（イングレス）」は、**ずっと 0 件**。
- Tailscale Funnel は使わない。
- 無料の枠を超えるものを作らない。「Upgrade（支払いのある契約に上げる）」は押さない。
- クラウドに、本物の家計のデータを入れない（段階 B まで）。

## 2. 段階 A の手順

### A-1：鍵を用意する（本人）

1. 予備の SSH の鍵を、家のパソコンで作る（PowerShell。パスフレーズを聞かれたら、自分で決めて入力する）。

   ```powershell
   ssh-keygen -t ed25519 -f "$HOME\.ssh\hb_cloud"
   ```

   ふだんは使いません。22 番は閉じているので、この鍵があっても外からは入れません。Tailscale が入らなかったときに、直すためのものです。
2. Tailscale の管理画面（login.tailscale.com）→ Settings → Keys → **Generate auth key**。
   - **Reusable は切る**（1 回だけ使える鍵）
   - 有効期限は **1 日**
   - Ephemeral は切る。**Tags は付けない**（付けると、あとで Tailscale SSH で入れなくなる）
3. 出てきた鍵は、A-3 で使うまで手元に置く。**チャットにも、ファイルにも書かない**（メモ帳に一時的に貼り、使ったら閉じる）。
   - 鍵は 1 日で切れる。A-3 で空きがなくて日をまたいだら、作り直す。

### A-2：ネットワークを作り、ドアを閉める（本人）

サーバーより**先に**ネットワークを作ります。そうすると、ドアが一度も開きません。

1. Oracle Cloud の画面 → 右上の地域が **Japan East（Tokyo）** であることを確かめる。
2. Networking → Virtual cloud networks → **Start VCN Wizard** → 「VCN with Internet Connectivity」。名前は自由（例：`hb-vcn`）。ほかは、そのままで作る。
3. できた VCN → Security Lists → **Default Security List** → Ingress Rules を、**すべて選んで削除**する（22 番、ICMP の規則も）。
4. もう 1 つのセキュリティ・リスト（プライベートのサブネット用）があれば、そのイングレスも削除する。
5. **Egress Rules（中から外へ）は残す**（サーバーがインターネットから部品を取るために要る）。
6. 確認：どのセキュリティ・リストも、Ingress Rules が 0 件。

### A-3：サーバーを作る（本人）

Compute → Instances → **Create instance**。

| 項目 | 選ぶもの |
|---|---|
| Name | 自由（あとで Tailscale に出る名前とは別でよい） |
| Image | **Oracle Linux 9**（Change image から） |
| Shape | **Ampere** → VM.Standard.A1.Flex → **1 OCPU・6 GB**。「Always Free-eligible」と出ていることを確かめる |
| Networking | A-2 の VCN の **public subnet**。「Assign a public IPv4 address」は**オン**（中から外へつなぐために要る。ドアは閉じている） |
| SSH keys | 「Upload public key」で、`hb_cloud.pub`（A-1 の 1 で作った、`.pub` の方）を選ぶ |
| Boot volume | そのまま |
| Advanced options → Management → **Initialization script**（cloud-init） | 下の内容を貼る |

```yaml
#cloud-config
runcmd:
  - ['sh', '-c', 'curl -fsSL https://tailscale.com/install.sh | sh']
  - ['tailscale', 'up', '--auth-key=（A-1 の鍵）', '--ssh', '--accept-dns=false', '--hostname=（サーバーの名前。自分で決める）']
```

`--accept-dns=false` は、Tailscale が Oracle のサーバーに勧めている設定です（サーバー側の名前の調べ方を変えない）。

#### 「Out of host capacity（空きがない）」と出たら

東京では、よく出ます。作り方の間違いではありません。

1. **時間をおいて、もう一度「Create」を押す。** 朝・昼・夜など、時間を変えて 1 日に数回。作るたびに、Tailscale の鍵が切れていないか確かめる。
2. 空きがないまま **12 月 16 日の夜** になったら、段階 A はそこで止めて、面接は 046（家のパソコン）で見せる（日付は Q045-1）。
3. もう 1 つの手は、**支払いのある契約（Pay As You Go）に上げる**こと。公式の文書では、空きがないときの手として書かれていて、無料の枠の分は請求されません。**今は上げない**と決めています。上げると決めた場合は、先に予算の知らせ（Billing → Budgets）を、少ない金額で設定します。
4. 自動で作り直し続けるスクリプトは、使わない。

### A-4：つながることと、外から開けないことを確かめる

1. 本人：サーバーを作って 5 分ほど待ち、Tailscale の管理画面の Machines に、サーバーが出ることを見る。
2. 本人：そのサーバーの「…」→ **Disable key expiry**（期限が来て、つながらなくなるのを防ぐ）。
3. Claude：`ssh opc@（サーバーの名前） "uname -m; cat /etc/oracle-release"` で入る（`aarch64` と Oracle Linux 9 が出る）。
   - はじめは、Tailscale の確認の URL が出る。本人がブラウザで開いて承認する（承認は 12 時間もつ）。
4. 本人：**外から開けないことを確かめる。** 家のパソコンの Tailscale を切ってから、公開 IP（Oracle の画面の「Public IP address」）に向けて実行する。

   ```powershell
   tailscale down
   foreach ($p in 22, 80, 443, 3306, 8080) { Test-NetConnection （公開 IP） -Port $p | Select-Object RemotePort, TcpTestSucceeded }
   tailscale up
   ```

   **5 つとも `False`** なら成功。1 つでも `True` なら、そこで止めて A-2 を見直す。
5. 本人：Oracle の画面で、イングレスの規則が 0 件のままであることを見る。

**Tailscale に出てこないとき**：鍵の期限切れか、貼り間違いが多い。サーバーを消して（Terminate）作り直すと、また空き待ちになるので、消す前に Claude に相談する。予備の SSH の鍵で直せる（22 番を**自分の家の IP からだけ**一時的に開け、直したら、すぐ消す）。

### A-5：防火壁と時刻（Claude）

Oracle の画面の規則に加えて、サーバーの中でも外からの通信を断ります（二重の守り）。

```bash
sudo timedatectl set-timezone Asia/Tokyo
sudo firewall-cmd --permanent --zone=trusted --add-interface=tailscale0
sudo firewall-cmd --permanent --zone=public --remove-service=ssh
sudo firewall-cmd --reload
sudo firewall-cmd --zone=public --list-all
```

- 確認：`public` の `services` に `ssh` がない。もう一度 `ssh opc@（サーバーの名前）` で入れる。
- このあとは、予備の SSH の鍵で直すときに、サーバーの中の許可も要る。段階 A はサーバーに `demo` しかないので、直せなければ作り直す。

### A-6：MySQL 9.7（Claude と本人）

1. Claude：公式の配布元を足して入れる。

   ```bash
   curl -fLO https://dev.mysql.com/get/mysql97-community-release-el9-1.noarch.rpm
   md5sum mysql97-community-release-el9-1.noarch.rpm
   sudo dnf install -y ./mysql97-community-release-el9-1.noarch.rpm
   sudo dnf install -y mysql-community-server
   ```

   - `md5sum` の結果が、公式のダウンロードのページの値と同じことを確かめてから入れる。
   - この URL と、Arm 向けの部品があることは、**まだ確かめていない**。違っていたら、公式のページ（dev.mysql.com/downloads/repo/yum/）で正しいものを調べる。
2. Claude：`127.0.0.1` だけで待ち受けるようにして、起動する。`/etc/my.cnf` の `[mysqld]` に、次の 2 行を足す。

   ```ini
   bind-address=127.0.0.1
   mysqlx-bind-address=127.0.0.1
   ```

   ```bash
   sudo systemctl enable --now mysqld
   sudo ss -tlnp | grep mysqld
   ```

   確認：`127.0.0.1:3306` と `127.0.0.1:33060` だけ。
3. **本人**：自分のターミナルで `ssh opc@（サーバーの名前）` で入り、次を行う（パスワードは、ここだけで入力する）。
   1. 一時のパスワードを見る：`sudo grep 'temporary password' /var/log/mysqld.log`
   2. `mysql -u root -p` で入り、`root` のパスワードを変える（大文字・小文字・数字・記号を入れて 8 文字以上）。

      ```sql
      ALTER USER 'root'@'localhost' IDENTIFIED BY '（新しいパスワード）';
      ```

   3. データベースと、アプリ用の利用者を作る（[README の起動方法](../../README.md#起動方法) と同じ）。アプリ用のパスワードは、家とは別のものにする。

      ```sql
      CREATE DATABASE householdbudget CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci;
      CREATE USER 'hb_app'@'localhost' IDENTIFIED BY '（アプリ用のパスワード）';
      GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, REFERENCES ON householdbudget.* TO 'hb_app'@'localhost';
      ```

### A-7：Java 25 とアプリ（Claude と本人）

1. Claude：Java を入れる。

   ```bash
   sudo dnf install -y java-25-openjdk-headless
   java -version
   ```

   - パッケージがなければ、Eclipse Temurin（Adoptium）の配布元を足して `temurin-25-jre-headless` を入れる。
2. Claude：アプリ専用の利用者（ログインできない）と、置き場所を作る。

   ```bash
   sudo useradd --system --no-create-home --shell /sbin/nologin hbapp
   sudo mkdir -p /opt/household-budget /etc/household-budget
   ```

3. Claude：家の毎日用の jar（タグから作って、確かめてあるもの）を送る。

   ```powershell
   Get-Content "$env:LOCALAPPDATA\HouseholdBudget\version.txt"
   scp "$env:LOCALAPPDATA\HouseholdBudget\household-budget.jar" opc@（サーバーの名前）:/tmp/
   ```

   ```bash
   sudo install -m 644 /tmp/household-budget.jar /opt/household-budget/household-budget.jar
   rm /tmp/household-budget.jar
   ```

4. **本人**：DB の接続の値を、サーバーのファイルに書く（`sudo vi /etc/household-budget/env`）。中身は次の 3 行で、`（…）` を自分の値にする。接続先は、[README の起動方法](../../README.md#起動方法) の形で、ホストはサーバー自身。

   ```
   HB_DB_URL='（接続先）'
   HB_DB_USER='（アプリ用の利用者の名前）'
   HB_DB_PASSWORD='（アプリ用のパスワード）'
   ```

   - パスワードに `'` と `\` は使わない（このファイルで、正しく読めなくなる）。
   - 書いたら `sudo chmod 600 /etc/household-budget/env`。
   - Claude は、このファイルの中身を表示しない。権限と行の数だけを確かめる：`sudo stat -c '%a %U' /etc/household-budget/env`（`600 root`）、`sudo grep -c '^HB_DB_' /etc/household-budget/env`（`3`）。
5. Claude：自動で動かす設定を作る（`/etc/systemd/system/household-budget.service`）。

   ```ini
   [Unit]
   Description=HouseholdBudget
   After=network.target mysqld.service
   Wants=mysqld.service

   [Service]
   User=hbapp
   WorkingDirectory=/opt/household-budget
   EnvironmentFile=/etc/household-budget/env
   ExecStart=/usr/bin/java -jar /opt/household-budget/household-budget.jar --server.address=127.0.0.1
   SuccessExitStatus=143
   Restart=on-failure
   RestartSec=10

   [Install]
   WantedBy=multi-user.target
   ```

   ```bash
   sudo systemctl daemon-reload
   sudo systemctl enable --now household-budget
   systemctl status household-budget --no-pager
   curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/login
   sudo ss -tlnp | grep java
   ```

   確認：`200` が出る。Java は `127.0.0.1:8080` だけ。動かないときは `sudo journalctl -u household-budget -n 50`。

### A-8：`demo` のデータだけを移す（本人と Claude）

テーブルは、A-7 でアプリを起動したときにできています。家のデータベースから、`demo` の行だけを書き出します。**本物の家計の行は、書き出しません。**

1. **本人**：家の PowerShell で、`demo` の番号（id）を調べる。`mysql` が見つからないときは、`C:\Program Files\MySQL\MySQL Server 9.7\bin\` の下のものを使う。

   ```powershell
   mysql -u root -p -e "SELECT id, username FROM householdbudget.users WHERE username = 'demo';"
   ```

2. **本人**：書き出す（`N` を、1 で出た番号にする。2 か所）。

   ```powershell
   mysqldump -u root -p --no-create-info --complete-insert --single-transaction --no-tablespaces --set-gtid-purged=OFF --where="id=N" --result-file="$env:TEMP\hb-demo-1.sql" householdbudget users
   mysqldump -u root -p --no-create-info --complete-insert --single-transaction --no-tablespaces --set-gtid-purged=OFF --where="user_id=N" --result-file="$env:TEMP\hb-demo-2.sql" householdbudget categories vendors payment_methods budgets transactions
   ```

3. **本人**：送る。

   ```powershell
   scp "$env:TEMP\hb-demo-1.sql" "$env:TEMP\hb-demo-2.sql" opc@（サーバーの名前）:
   ```

4. **本人**：サーバーに入って読み込み、確かめる。

   ```bash
   mysql -u root -p householdbudget < hb-demo-1.sql
   mysql -u root -p householdbudget < hb-demo-2.sql
   mysql -u root -p householdbudget -e "SELECT username FROM users; SELECT COUNT(*), COUNT(DISTINCT user_id) FROM transactions;"
   ```

   確認：利用者は **`demo` だけ**。`COUNT(DISTINCT user_id)` は 1。件数が、家の `demo` の取引の件数と同じ。`demo` 以外が出たら、そこで止めて、クラウドのデータベースを作り直す。
5. **本人**：書き出したファイルを、両方から消す。

   ```bash
   rm hb-demo-1.sql hb-demo-2.sql
   ```

   ```powershell
   Remove-Item "$env:TEMP\hb-demo-1.sql", "$env:TEMP\hb-demo-2.sql"
   ```

### A-9：iPad から開く（本人と Claude）

1. Claude：Serve を入れる。

   ```bash
   sudo tailscale serve --bg --http=80 http://127.0.0.1:8080
   sudo tailscale serve status
   sudo tailscale funnel status
   ```

   確認：Serve は `tailnet only`（Funnel はオフ）。
2. 本人：iPad の Tailscale を入れて、Safari で `http://（サーバーの名前）/` を横向きで開き、`demo` でログインして、全画面を触る（[046 の手順書](issue-046-ipad-remote.md) の段階 1 の 6 と同じ順）。
3. 本人：**家のパソコンの電源に関係なく開けること**を確かめる（iPad を、スマホのテザリングにつないで開く）。
4. 本人：iPad の Tailscale を切ると、開けないことを確かめる。スマホ（Tailscale を切って、モバイル回線）で、公開 IP を開いても、つながらないことも確かめる。
5. Claude：`sudo reboot` して、3 分ほど待ち、何もしなくても開けることを確かめる。

### A-10：面接の手順を直す（Claude）

- `docs/ipad-demo.md` に、クラウドで見せる形を足す（046 の形は、予備として残す）。
- `docs/security.md` に、クラウドの守り（イングレス 0 件、`127.0.0.1`、Tailscale だけ）を足す。
- **面接の前の日に、サーバーが動いていることを確かめる。** 無料の枠のサーバーは、7 日のあいだ、ほとんど使われないと、止められることがあります（止める前に、Oracle からメールが来ます）。止まっていたら、Oracle の画面で Start します。だめなら、046 の形で見せます。

### 段階 A が終わったと言える条件

- [ ] iPad から、Tailscale 越しに、`demo` で全画面が使える
- [ ] Tailscale を切ると開けない。公開 IP の 22・80・443・3306・8080 番につながらない
- [ ] イングレスの規則が 0 件。アプリと MySQL は `127.0.0.1` だけ。Funnel はオフ
- [ ] サーバーを再起動しても、自動で動く
- [ ] クラウドの利用者は `demo` だけ
- [ ] 費用が 0 円（Oracle の画面の Billing → Cost Analysis）

## 3. 段階 B（面接のあと。始める前に、詳しい手順を書く）

| 手順 | すること |
|---|---|
| B-1 | 毎日の控え（サーバーで `mysqldump`、14 日分）と、**家のパソコンへの取り寄せ（毎日）** |
| B-2 | 戻しの確かめ（控えを別の名前のデータベースに読み込んで、件数を比べる） |
| B-3 | 新しい版の入れ替えのスクリプト（`scripts\deploy-cloud.ps1`。起動しなければ、1 つ前の jar に戻す） |
| B-4 | **OS の更新を自動で入れる設定**（`dnf-automatic`。守りに関わる更新を、毎日自動で入れる。カーネルなど再起動が要る更新のときの再起動のしかたも決める）。**本物の家計のデータを入れる前に行う** |
| B-5 | 本物の家計のデータを移す。件数と画面を比べる |
| B-6 | 家の毎日用の名前を「家計簿（開発）」に変える |
| B-7 | **クラウドで 1〜2 週間使ってから**、家の本物のデータを消す |
| B-8 | 文書（設計書 1.5・1.6、README、security、known-limitations） |

- B-1 で気をつけること：Tailscale SSH は、12 時間ごとにブラウザでの承認を求めるので、そのままでは、毎日の取り寄せが自動で動かない。やり方（Tailscale の設定を変えるか、普通の SSH の鍵を使うか）を、段階 B の最初に決める。
- サーバーが止められて困るようなら、そのときに、支払いのある契約に上げるか決める。

## 4. 決まっていない点

| 番号 | 決まっていない点 | おすすめ |
|---|---|---|
| Q045-1 | 空きがないとき、いつ打ち切るか | **決まった（12月11日）**：12 月 16 日の夜 |
| Q045-2 | 段階 A ができた場合、面接でどちらを見せるか | **決まった（12月11日）**：12 月 18 日までに A-9 まで確かめられたら、クラウド。間に合わなければ 046。046 の形は、どちらの場合も予備に残す |
| Q045-3 | `demo` のデータの入れ方 | **決まった（12月11日）**：家から `demo` の分だけを移す（A-8） |
| Q045-4 | 段階 A の jar の入れ方 | **決まった（12月11日）**：毎日用の jar をそのまま送る。入れ替えのスクリプトは段階 B で作る |

## 5. まだ確かめていないこと

- MySQL 9.7 の、Oracle Linux 9（Arm）向けの部品と、配布元を足すファイルの URL（A-6 で確かめる）。
- `java-25-openjdk-headless` が、そのサーバーで入ること（配布元の一覧では、あるように見えた。A-7 で確かめる）。
- Oracle の画面の項目の名前は、変わっていることがある。違っていたら、画面の文字を Claude に伝える。

## 6. 記録

- 2026年12月11日：調査と、issue の書き直し（段階 0）。本人が決めて、段階を A と B に分けた。この手順書を書いた。
- 2026年12月11日：相談役が A-1〜A-5 を確かめて ok。Q045-1〜4 はおすすめのとおりに決めた。段階 B に、本物のデータを入れる前の OS の自動更新（B-4）を足した（本人）。
