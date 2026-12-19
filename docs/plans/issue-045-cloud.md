# issue 045：クラウドに置いて、Tailscale で自分だけが使う

全体の位置づけは [実行計画書](execution-plan.md) を見てください。この文書は、[issue 045](../issues/045-本番と開発のデータベースを分ける.md) の手順書です。

> **状態（2026年12月19日）**：段階 A は ● 完了。面接は 12 月 21 日。段階 B は面接のあと。

- ブランチ：`feature/issue-045-cloud`。
- **IP アドレス、サーバーやパソコンの名前、tailnet の名前、パスワード、Tailscale の鍵は、どこにも書かない**（この手順書の `（…）` は、**かっこも含めて**、自分の値に置きかえる。例：`IDENTIFIED BY '（新しいパスワード）'` は `IDENTIFIED BY '自分のパスワード'` にする。かっこは入れない）。
- 要件定義書は変えない（Tailscale の通り道からだけ開けるので、インターネットへの公開に当たらない）。
- アプリのコードは変えない。
- 「本人」はあなた、「Claude」は Claude Code。**Oracle・Tailscale の画面の操作と、パスワードや鍵を入力する作業は本人。**

## 1. 段階 A の全体（`demo` のデータだけのクラウド）

| 手順 | すること | だれ | 目安 |
|---|---|---|---|
| A-0 | 支払いのある契約（Pay As You Go）に上げる前の守り（クォータ・予算の知らせ）と、上げたあとの確かめ | 本人 | 40 分＋1 週間、毎日 2 分 |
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
- 無料の枠を超えるものを作らない。支払いのある契約に上げるのは、**A-0 の 1・2 が終わってから**。
- クラウドに、本物の家計のデータを入れない（段階 B まで）。

## 2. 段階 A の手順

### A-0：支払いのある契約に上げる前の守り（本人）

2026年12月11日に、段階 A で Pay As You Go に上げると決めた（本人）。上げると、無料の枠を超えた分は、カードに請求されます。そこで、**上げる前に**、超えるものを作れなくする「クォータ」と、お金がかかり始めたら知らせる「予算の知らせ」を入れます。

- 無料の枠は、**Arm（A1）で合計 2 OCPU・12 GB** を前提にする（2026年に、4 OCPU・24 GB から減ったとされる。12月11日に読んだ Oracle の公式の文書も「月 1,500 OCPU 時間・9,000 GB 時間＝2 OCPU・12 GB」だった）。クォータは、その半分の **1 OCPU・6 GB** にする。
- クォータは「これ以上は作れない」という、自分で決める上限です。予算の知らせは、知らせるだけで、**止めはしません**。2 つを組み合わせます。

#### 1. クォータの文を貼る（上げる前）

Oracle の画面 → **Governance & Administration** → **Quota policies**（画面によっては Tenancy Management → Limits, Quotas and Usage の近く）→ **Create quota policy**。

- 名前：自由（例：`hb-free-only`）。コンパートメントは **ルート（テナンシーと同じ名前のもの）**。
- 文（Statements）に、次をそのまま貼る。

```text
zero compute-core quotas in tenancy
set compute-core quota standard-a1-core-count to 1 in tenancy
set compute-core quota standard-a1-core-regional-count to 1 in tenancy
zero compute-memory quotas in tenancy
set compute-memory quota standard-a1-memory-count to 6 in tenancy
set compute-memory quota standard-a1-memory-regional-count to 6 in tenancy
set block-storage quota total-storage-gb to 200 in tenancy
set block-storage quota backup-count to 5 in tenancy
zero database quotas in tenancy
zero load-balancer quotas in tenancy
zero container-engine quotas in tenancy
zero streaming quotas in tenancy
zero object-storage quotas in tenancy
zero vcn quota reserved-public-ip-count in tenancy
```

| 行 | 意味 |
|---|---|
| 1〜3 | サーバーの CPU：まず全部の種類を 0 にし、そのあと Arm（A1）だけを 1 にする |
| 4〜6 | サーバーのメモリ：全部 0 にし、A1 だけを 6 GB にする |
| 7・8 | ディスク：合計 200 GB、控え 5 つまで（無料の枠と同じ） |
| 9〜13 | 使わないサービス（データベース、ロードバランサー、Kubernetes、Streaming、オブジェクト・ストレージ）を 0 にする |
| 14 | 予約した公開 IP を 0 にする（サーバーの公開 IP は「予約」ではないので、影響しない） |

- **3 行目と 6 行目（`regional` の付いた名前）は、2026年12月11日に足した。** はじめの 12 行では、A1 のサーバーが作れなかった（1 行目・4 行目の「全部を 0」が、地域ごとの A1 の上限も 0 にしていたためと見られる）。本人が 2 行を足して、作れた。
- 名前は、Oracle の公式の文書（Compute・Block Volume・Database・Load Balancing・Container Engine・Streaming・Object Storage・Networking のクォータのページ）で確かめた（3・6 行目は、本人が画面で確かめた）。**1・4・9〜13 行のような「種類ごと全部を 0（`zero 〔種類〕 quotas`）」の形は、公式の文書では、データベース（`zero database quotas in tenancy`）の例だけで確かめた**。ほかの種類で画面が受け付けなければ、出た文字を Claude に伝える。
- 文は、上から順に読まれ、**あとの文が、前の文を上書きする**（公式の文書）。そのため、1 行目で 0 にしたあと、2・3 行目で A1 だけを 1 にできる。**順番を変えない。**
- 7 行目の `total-storage-gb` が、起動用のディスク（標準 50 GB）を数えに入れるかは、公式の文書では分からなかった。どちらでも、無料の枠の中に収まる。
- **クォータで止められないもの**：MySQL HeatWave、NoSQL、Functions、Network Load Balancer は、公式の文書にクォータの名前が見つからなかった。これらは作らない（もし作ってしまったら、予算の知らせで気づく）。
- すでに A-3 でサーバー（1 OCPU・6 GB）を作ってあっても、このクォータで止まることはない（ちょうど上限と同じ）。

#### 2. 予算の知らせ（上げる前）

Oracle の画面 → **Billing & Cost Management** → **Budgets** → **Create Budget**。

| 項目 | 入れるもの |
|---|---|
| 対象（Scope） | **コンパートメント**：ルート（テナンシー全体。子のコンパートメントも数えに入る） |
| 期間 | 毎月（Monthly） |
| 金額 | **100**（通貨は画面の表示を見る。円でなければ、Claude に伝える） |
| 知らせ 1 | **Actual（実際の額）**、**1%**（1 円でもかかったら） |
| 知らせ 2 | **Forecast（見込みの額）**、**100%**（月末に 100 円を超えそうなら） |
| 知らせの宛先 | 自分のメールアドレス |

- 予算の知らせは、**24 時間ごとに**確かめられる（公式の文書）。そのため、かかり始めてから、知らせが来るまで、最大で 1 日ほど遅れる。4 の毎日の確かめは、そのためにも行う。
- 知らせは、お金がかかるのを**止めない**。来たら、すぐに Cost Analysis で、何にかかっているかを見る。

#### 3. 上げる（本人）

1・2 が終わったら、Billing & Cost Management → **Upgrade and Manage Payment** から、Pay As You Go に上げる。終わると、メールが来る。

#### 4. 上げたあと、クォータが効いていることを確かめる（本人）

**もう 1 台を実際に作る試しは、行わない**（2026年12月11日、本人が決めた。クォータが効いていなかったときに、本当にできてしまうため）。次で確かめる。

1. **Limits, Quotas and Usage** の画面で、A1 の CPU のクォータが 1、メモリが 6 であることを見る。サーバーを作る前は Available が 1・6、作ったあとは、CPU が Usage 1・Available 0、メモリが Usage 6・Available 0 になる。
2. クォータが「作るのを止める」ことは、はじめにサーバーを作ろうとして止められたこと（`regional` の 2 行が足りなかった）で分かっている。

結果（2026年12月11日）：
- 作る前の画面で、A1 の CPU は Available 1、メモリは Available 6。
- 作ったあと（今）は、CPU が Usage 1・Available 0、メモリが Usage 6・Available 0。
- はじめにサーバーを作ろうとしたとき、クォータで止められた。
- AMD の Micro が作れないことは、確かめていない。

#### 5. 1 週間、毎日、0 円かを見る（本人）

上げた日から 7 日間、1 日 1 回、2 分。

1. Billing & Cost Management → **Cost Analysis**。
2. 期間を「今月（Month to date）」、まとめ方（Grouping）を **Service** にする。
3. 合計が **0**（または、通貨の表示で 0.00）であることを見る。0 でなければ、どのサービスかを見て、Claude に伝える。
4. 予算の知らせのメールが来ていないかを見る（迷惑メールのフォルダも）。
5. 下の表に、日付と合計を書く（この手順書に書いてよいのは、日付と金額だけ）。

| 日 | 合計 | 気づいたこと |
|---|---|---|
| 1 日目（12/12、17:26 に見た） | ¥0（12/1〜12/12 UTC、Daily） | 12/11・12/12（UTC）の Block Storage・Compute・Telemetry・Virtual Cloud Network は、どれも 0 円。hb-budget のメールは来ていない（迷惑メールも確かめた） |
| 2 日目（12/13、20:38 に見た） | ¥0（12/1〜12/13） | 12/11・12/12・12/13 の行とも、Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスが 0 円。予算のメールは来ていない |
| 3 日目（12/14） | ¥0 | Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスとも 0 円。予算のメールは来ていない（迷惑メールも確かめた） |
| 4 日目（12/15） | ¥0 | Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスとも 0 円。予算のメールは来ていない（迷惑メールも確かめた） |
| 5 日目（12/16） | ¥0 | Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスとも 0 円。予算のメールは来ていない（迷惑メールも確かめた） |
| 6 日目（12/17） | ¥0 | Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスとも 0 円。予算のメールは来ていない（迷惑メールも確かめた） |
| 7 日目（12/18） | ¥0 | Block Storage・Compute・Telemetry・Virtual Cloud Network の 4 サービスとも 0 円。予算のメールは来ていない（迷惑メールも確かめた） |

- 2026年12月19日 12:50 に見た表では、12/11〜12/19 のすべての日が 0 円だった。表の注意書きには「使った分が出るまで約 24 時間かかる」とある。
- Cost Analysis の数字は、少し遅れて出ることがある。1 日目に 0 でも、2〜3 日目まで見る。
- 7 日間 0 円なら、そのあとは、月に 1 回見る（予算の知らせは、ずっと入れたまま）。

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
3. もう 1 つの手は、**支払いのある契約（Pay As You Go）に上げる**こと。公式の文書では、空きがないときの手として書かれていて、無料の枠の分は請求されません。**12月11日に、上げると決めた。上げる前に、必ず A-0 を行う。**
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
sudo systemctl disable --now rpcbind.socket rpcbind.service
sudo ss -tulnH
```

- rpcbind（111 番）は、Oracle Linux に最初から入っていて、外向きに待ち受けている。このアプリでは使わないので止める（2026年12月11日、本人が決めた）。

- 確認：`public` の `services` に `ssh` がない。もう一度 `ssh opc@（サーバーの名前）` で入れる。
- このあとは、予備の SSH の鍵で直すときに、サーバーの中の許可も要る。段階 A はサーバーに `demo` しかないので、直せなければ作り直す。

### A-6：MySQL 9.7（Claude と本人）

1. Claude：公式の配布元を足して入れる。**入れるものが本物かは、署名（GPG）で確かめる**（md5 は使わない。2026年12月11日、本人が決めた）。

   ```bash
   # 公式の鍵を取り、指紋が公式の文書と同じかを見る
   curl -fsSLo /tmp/mysql-key.asc https://repo.mysql.com/RPM-GPG-KEY-mysql-2025
   gpg --show-keys --with-fingerprint /tmp/mysql-key.asc
   sudo rpm --import /tmp/mysql-key.asc
   # 配布元を足すファイルの署名を見てから入れる
   curl -fLO https://dev.mysql.com/get/mysql97-community-release-el9-1.noarch.rpm
   rpm --checksig mysql97-community-release-el9-1.noarch.rpm
   sudo dnf install -y ./mysql97-community-release-el9-1.noarch.rpm
   grep -E '^\[|enabled|gpgcheck|gpgkey' /etc/yum.repos.d/mysql-community.repo
   sudo dnf install -y mysql-community-server
   rpm -qi mysql-community-server | grep -E '^(Version|Architecture|Signature)'
   ```

   - 公式の鍵（MySQL 9.7 の文書「Signature Checking Using GnuPG」）：鍵の ID `B7B3B788A8D3785C`、指紋 `BCA4 3417 C3B4 85DD 128E C6D4 B7B3 B788 A8D3 785C`。`gpg --show-keys` の指紋が、これと同じであること。
   - 鍵のファイルは **`-2025`** を使う。公式の文書が示す `-2023` は、同じ指紋だが **2025-10-22 で期限切れ**。`-2025` は、同じ鍵の期限を 2027-10-23 まで延ばした版（2026年12月11日に確かめた）。
   - `rpm --checksig` が `digests signatures OK` であること（`NOT OK` や `MISSING KEYS` なら止める）。
   - 配布元のファイルで、使う配布元（9.7）が `gpgcheck=1` で、`gpgkey` があること。`gpgkey` の鍵の指紋も、上と同じか見る。
   - 入れた `mysql-community-server` の `Signature` に、鍵の ID `b7b3b788a8d3785c` が出ること。
   - 配布元を足すファイルの URL と、Arm 向けの部品があることは、2026年12月11日に確かめた（9.7.4.1、aarch64）。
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

#### root のパスワードが合わないとき（やり直し）

2026年12月11日、A-8 で root に入れなかったので足した。アプリ用の `hb_app` には影響しない。

| 順 | だれ | すること |
|---|---|---|
| 1 | Claude | `sudo systemctl stop household-budget`（アプリを止める） |
| 2 | Claude | `sudo systemctl set-environment MYSQLD_OPTS="--skip-grant-tables --skip-networking"` → `sudo systemctl restart mysqld`。`sudo ss -tlnp \| grep mysqld` で、**待ち受けが何もない**ことを確かめる |
| 3 | 本人 | `mysql -u root`（パスワードなしで入れる）→ `FLUSH PRIVILEGES;` → `ALTER USER 'root'@'localhost' IDENTIFIED BY '（新しいパスワード）';` → `exit` |
| 4 | Claude | `sudo systemctl unset-environment MYSQLD_OPTS` → `sudo systemctl restart mysqld`。`systemctl show-environment` に `MYSQLD_OPTS` がないこと、待ち受けが `127.0.0.1:3306`・`127.0.0.1:33060` だけであることを確かめる |
| 5 | 本人 | `mysql -u root -p` で、新しいパスワードで入れることを確かめる |
| 6 | Claude | `sudo systemctl start household-budget` → ログインの画面が 200 |

- 2 から 4 のあいだは、サーバーの中からなら、パスワードなしで MySQL に入れる状態。**3 が終わったら、すぐ 4 を行う。** `--skip-networking` で、TCP の待ち受けは止めている（Tailscale からも入れない）。
- 3 の `FLUSH PRIVILEGES;` は、`--skip-grant-tables` の中で `ALTER USER` を使えるようにするためのもの（先に行う）。
- MySQL のクライアントは、`IDENTIFIED` や `PASSWORD` を含む行を、履歴（`~/.mysql_history`）に残さない（標準の設定）。
- 新しいパスワードは、すぐにパスワード管理の道具などに控える。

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

- [x] iPad から、Tailscale 越しに、`demo` で全画面が使える
- [x] Tailscale を切ると開けない。公開 IP の 22・80・443・3306・8080 番につながらない
- [x] イングレスの規則が 0 件。アプリと MySQL は `127.0.0.1` だけ。Funnel はオフ
- [x] サーバーを再起動しても、自動で動く
- [x] クラウドの利用者は `demo` だけ
- [x] 費用が 0 円（A-0 の 5 の表。7 日間）
- [x] クォータ（A1 は 1 OCPU・6 GB まで）が効いている（A-0 の 4）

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
- 支払いのある契約には、段階 A で上げた（A-0）。上げても、使っていないサーバーが止められなくなるかは、公式の文書では確かめられていないので、家への毎日の取り寄せ（B-1）は、そのまま行う。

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
- 2026年12月11日：段階 A で Pay As You Go に上げると決めた（本人）。上げる前の守り（A-0：クォータ・予算の知らせ・上げたあとの確かめ・7 日間の費用の確かめ）を足した。クォータの名前は、Oracle の公式の文書で確かめた。
- 2026年12月11日：A-3。サーバーを作り、Tailscale に出た（鍵の期限は切った）。クォータは、A1 の regional の 2 行を足して 14 行にした（本人）。
- 2026年12月11日：A-4。Tailscale SSH で入れた（Arm、Oracle Linux 9.8）。本人が、Tailscale を切って公開 IP の 22・80・111・443・3306・8080 番を確かめ、全部つながらなかった。イングレスは 0 件のまま。
- 2026年12月11日：A-5。時刻を日本時間にした。Tailscale の通り道を trusted に入れ、public から ssh を外した。rpcbind を止めた（本人が決めた）。つなぎ直せることを確かめた。外向きに待ち受けるのは sshd（防火壁で断る）と Tailscale の UDP 41641 だけ。
- 2026年12月11日：A-6 の 1・2。MySQL の公式の鍵（`-2025`。指紋が公式の文書と同じ）を取り込み、配布元を足すファイルの署名が OK であることを見てから入れた。配布元の 13 か所すべてが `gpgcheck=1`・`gpgkey` は `-2025`。入れた 6 つの部品（9.7.4.1、aarch64）は、すべて鍵の ID `b7b3b788a8d3785c` の署名。`/etc/my.cnf` に `127.0.0.1` で待ち受ける 2 行を足し（もとのファイルは `/etc/my.cnf.orig`）、起動した。待ち受けは `127.0.0.1:3306` と `127.0.0.1:33060` だけ。
- 2026年12月11日：A-6 の 3（root のパスワードの変更、データベースと hb_app の作成）を本人が行った。
- 2026年12月11日：A-7 の 1〜3。Java 25（java-25-openjdk-headless 25.0.5.1、aarch64。Oracle Linux の配布元は gpgcheck=1 で、Oracle の鍵の署名）を入れた。利用者 hbapp と置き場所を作り、毎日用の jar（v1.30.2）を送った（家とサーバーで SHA-256 が同じ）。dnf は sudo で動かす（sudo なしだと、利用者ごとに鍵の取り込みを聞いてくる）。
- 2026年12月11日：A-7 の 4（env）を本人が書いた。権限 600 root、HB_DB_ の行が 3 つ（値は見ていない）。A-7 の 5：systemd のサービスを作って起動した。約 16 秒で起動し、ログインの画面は 200。Java の待ち受けは 127.0.0.1:8080 だけ。自動の起動は enabled。
- 2026年12月11日：A-8 で root に入れなかった。原因は、A-6 の 3 で、パスワードに手順書の「（ ）」まで入れていたこと（本人）。原因が分かる前に、「root のパスワードが合わないとき」の 1〜4 を行い、本人が新しいパスワードを設定した（5 で入れた）。ふつうの起動に戻り、待ち受けは 127.0.0.1 だけ、パスワードなしの root は断られることを確かめた。アプリを起動し直し、ログインの画面は 200。手順書の冒頭に、「（…）」はかっこも含めて置きかえると書いた。
- 2026年12月11日：本人が hb_app のパスワードを直した。はじめは env のファイルが前のままで、アプリが Access denied で起動できなかった（起動し直しのくり返しを止めた）。本人が env の 3 行目を直したあと、起動して、ログインの画面は 200。env は 600 root、HB_DB_ の行は 3 つのまま。
- 2026年12月11日：A-8。本人が demo の分だけを移した。利用者は demo だけ、COUNT(DISTINCT user_id) は 1、取引は家と同じ件数。書き出したファイルは、家とサーバーの両方から消した（サーバーに残っていないことを Claude が確かめた）。
- 2026年12月11日：A-9 の 1。Serve を入れた（HTTP の 80 番 → 127.0.0.1:8080、tailnet only、Funnel はオフ）。80 番の待ち受けは Tailscale の通り道だけ。家のパソコンから Tailscale 越しにログインの画面が 200。
- 2026年12月11日：A-9 の 2〜4（本人）。iPad（横向き）の Safari で、demo で全画面を触れた。家の Wi-Fi では夜は少し重く、テザリングでは軽かった（回線の混雑と見られる）。家のパソコンを落としても開けた。iPad の Tailscale を切ると開けず、モバイル回線から公開 IP を開いてもつながらなかった。
- 2026年12月11日：A-9 の 5。サーバーを再起動し、約 1 分 40 秒で、何もせずに Tailscale 越しにログインの画面が 200。tailscaled・mysqld・アプリ・firewalld は自動で起動。防火壁・時刻・rpcbind の停止・Serve（tailnet only、Funnel オフ）は残っていた。待ち受けは、再起動の前と同じ。
- 2026年12月11日：A-0 の 4（本人）。作る前の画面で A1 の CPU が Available 1・メモリが Available 6。今は CPU が Usage 1・Available 0、メモリが Usage 6・Available 0。はじめの作成はクォータで止められた。もう 1 台を作る試しは行わないと決めた。
- 2026年12月11日：A-10。`ipad-demo.md` にクラウドで見せる形（予備は 046）を、`security.md` にクラウドの守りを足した。段階 A の条件で残るのは、7 日間の費用の確かめだけ。
- 2026年12月19日：7 日間の費用の確かめ（12/12〜12/18）がすべて 0 円だった（本人）。段階 A の条件がそろったので、**段階 A は完了**。段階 B は面接のあと。
