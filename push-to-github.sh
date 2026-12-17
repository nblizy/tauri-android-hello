#!/usr/bin/env bash
# 一键把当前目录推到一个新建的 GitHub 仓库，并自动触发 Android APK 构建。
# 用法：
#   ./push-to-github.sh                 # 默认仓库名 tauri-android-hello，公开仓库
#   ./push-to-github.sh my-repo private # 自定义仓库名与可见性（public | private）
set -euo pipefail

REPO_NAME="${1:-tauri-android-hello}"
VISIBILITY="${2:-public}"

if [ "$VISIBILITY" != "public" ] && [ "$VISIBILITY" != "private" ]; then
  echo "可见性只能是 public 或 private" >&2
  exit 1
fi

# 1. 检查 GitHub 登录状态
if ! gh auth status >/dev/null 2>&1; then
  echo "尚未登录 GitHub，请先执行：gh auth login"
  exit 1
fi

OWNER="$(gh api user --jq .login)"

# 2. 确保本地已有提交
if ! git rev-parse --git-dir >/dev/null 2>&1; then
  git init -b main
fi
if ! git rev-parse --verify HEAD >/dev/null 2>&1; then
  git add -A
  git commit -m "feat: Tauri v2 Android hello world with GitHub Actions APK build"
fi

# 3. 创建仓库并推送
if gh repo view "${OWNER}/${REPO_NAME}" >/dev/null 2>&1; then
  echo "仓库 ${OWNER}/${REPO_NAME} 已存在，直接推送 main 分支"
  if git remote get-url origin >/dev/null 2>&1; then
    git remote set-url origin "https://github.com/${OWNER}/${REPO_NAME}.git"
  else
    git remote add origin "https://github.com/${OWNER}/${REPO_NAME}.git"
  fi
  git push -u origin "$(git branch --show-current)"
else
  gh repo create "${OWNER}/${REPO_NAME}" "--${VISIBILITY}" --source=. --remote=origin --push
fi

echo
echo "仓库地址：https://github.com/${OWNER}/${REPO_NAME}"
echo "Actions 页面：https://github.com/${OWNER}/${REPO_NAME}/actions"
