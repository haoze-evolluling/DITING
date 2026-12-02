import { readFileSync } from "node:fs";

function read(path) {
  return readFileSync(new URL(path, import.meta.url), "utf8");
}

function versionFileVersion() {
  const line = read("../../service/VERSION")
    .split(/\r?\n/)
    .map((value) => value.trim())
    .find((value) => value && !value.startsWith("#"));
  return (line ?? "").replace(/^v/, "");
}

const expected = versionFileVersion();
const packageJson = JSON.parse(read("../package.json"));

if (packageJson.version !== expected) {
  console.error(
    `[版本检查] desktop/service/VERSION 为 ${expected}，desktop/ui/package.json 为 ${packageJson.version}。`,
  );
  console.error("请同步版本号后再构建。");
  process.exit(1);
}
