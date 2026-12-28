const terminalSamples = {
  ubuntu: `pocketlinux@android:~$ lsb_release -a
Distributor ID: Ubuntu
Description:    Ubuntu 24.04 LTS
Release:        24.04
Codename:       noble

pocketlinux@android:~$ uname -m
aarch64

pocketlinux@android:~$ pocketlinux status
[ok] one-tap session active (no root)
[ok] desktop & terminal ready`,

  debian: `pocketlinux@android:~$ cat /etc/os-release
PRETTY_NAME="Debian GNU/Linux 12 (bookworm)"
NAME="Debian GNU/Linux"
VERSION_ID="12"
ID=debian

pocketlinux@android:~$ uname -m
aarch64

pocketlinux@android:~$ pocketlinux status
[ok] one-tap session active (no root)
[ok] desktop & terminal ready`,
};

const distroTitles = {
  ubuntu: "Ubuntu 24.04 LTS",
  debian: "Debian 12 (Bookworm)",
};

const distroNames = {
  ubuntu: "Ubuntu",
  debian: "Debian",
};

let currentMode = "setup";
let currentDistro = "ubuntu";
let launchTimer = null;

const modeButtons = document.querySelectorAll(".seg-btn");
const distroButtons = document.querySelectorAll(".distro-pill");
const termOutput = document.getElementById("term-output");
const desktopDistroLabel = document.getElementById("desktop-distro-label");
const launcherDistroTitle = document.getElementById("launcher-distro-title");
const viewSetup = document.getElementById("view-setup");
const viewDesktop = document.getElementById("view-desktop");
const viewTerminal = document.getElementById("view-terminal");
const oneTapBtn = document.getElementById("one-tap-btn");
const oneTapLabel = document.getElementById("one-tap-label");
const oneTapSub = document.getElementById("one-tap-sub");
const themeToggle = document.getElementById("theme-toggle");

function renderPreview() {
  termOutput.textContent = terminalSamples[currentDistro];
  desktopDistroLabel.textContent = distroNames[currentDistro];
  launcherDistroTitle.textContent = distroTitles[currentDistro];

  viewSetup.classList.toggle("is-active", currentMode === "setup");
  viewDesktop.classList.toggle("is-active", currentMode === "desktop");
  viewTerminal.classList.toggle("is-active", currentMode === "terminal");

  modeButtons.forEach((btn) => {
    const active = btn.dataset.mode === currentMode;
    btn.classList.toggle("is-active", active);
    btn.setAttribute("aria-selected", String(active));
  });

  distroButtons.forEach((btn) => {
    btn.classList.toggle("is-active", btn.dataset.distro === currentDistro);
  });
}

function resetOneTapButton() {
  if (launchTimer) {
    clearTimeout(launchTimer);
    launchTimer = null;
  }
  oneTapBtn.classList.remove("is-launching");
  oneTapLabel.textContent = "Tap to Launch Linux";
  oneTapSub.textContent = "No setup scripts required";
}

modeButtons.forEach((btn) => {
  btn.addEventListener("click", () => {
    currentMode = btn.dataset.mode;
    renderPreview();
  });
});

distroButtons.forEach((btn) => {
  btn.addEventListener("click", () => {
    currentDistro = btn.dataset.distro;
    resetOneTapButton();
    renderPreview();
  });
});

oneTapBtn.addEventListener("click", () => {
  if (launchTimer) return;
  oneTapBtn.classList.add("is-launching");
  oneTapLabel.textContent = `Starting ${distroNames[currentDistro]}...`;
  oneTapSub.textContent = "Preparing desktop & shell";

  launchTimer = setTimeout(() => {
    launchTimer = null;
    currentMode = "desktop";
    renderPreview();
    resetOneTapButton();
  }, 750);
});

themeToggle.addEventListener("click", () => {
  const root = document.documentElement;
  const next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
  root.setAttribute("data-theme", next);
  try {
    localStorage.setItem("pocketlinux-theme", next);
  } catch (e) {}
});

renderPreview();
