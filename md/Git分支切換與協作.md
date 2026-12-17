# DocBox 分支切換與協作

在 DocBox 專案根目錄開啟終端機。以下以 `main` 為個人開發分支、`desktop-port` 為桌面版合作分支。切換時 Git 會更新工作目錄中的檔案，無需重新下載專案。

## 1. 查看本機和遠端分支

```bash
git status
git fetch origin
git branch -a
```

`git branch` 只列出本機分支，加上 `-a` 就能看到遠端追蹤分支。若看到 `remotes/origin/desktop-port`，但本機還沒有 `desktop-port`，請接著做第 2 步。

切換前先檢查 `git status`。若有未提交的修改，先在原分支提交或暫存到 `git stash`，避免把修改帶到另一個分支。

## 2. 第一次切換到合作分支

```bash
git switch -c desktop-port --track origin/desktop-port
git branch
```

第一行會建立本機分支並設定它追蹤遠端的同名分支。若本機已經有 `desktop-port`，直接用第 4 步的切換指令即可。

確認星號 `*` 出現在 `desktop-port` 前面，就可以開始在合作分支上工作。

```text
* desktop-port
  list
  main
```

## 3. 和同學同步進度

每次開始開發前，先切到合作分支並拉取最新程式碼。

```bash
git switch desktop-port
git pull --ff-only
```

若 Git 提示無法快轉，代表本機和遠端的提交歷史已分岔。先和同學確認如何整合，避免強制推送覆蓋對方的工作。

完成修改後，先檢查檔案清單。確認所有變更都要提交後，再執行 `git add .`。若只想提交部分檔案，可改用 `git add 檔案路徑`。

```bash
git status
git add .
git diff --staged
git commit -m "描述你修改的內容"
git push
```

提交前用 `git diff --staged` 核對即將提交的內容，並將提交訊息換成實際修改說明。

## 4. 日後切換分支

回到個人分支

```bash
git switch main
```

回到合作分支

```bash
git switch desktop-port
```

隨時可用 `git branch --show-current` 查看目前的分支名稱。
