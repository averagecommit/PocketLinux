const terminalSamples = {
  ubuntu: `pocketlinux@android:~$ lsb_release -a
Distributor ID: Ubuntu
Description:    Ubuntu 24.04 LTS
Release:        24.04
Codename:       noble

pocketlinux@android:~$ uname -m
aarch64

pocketlinux@android:~$ pocketlinux desktop --start
[ok] starting desktop session (no root)
[ok] display ready — tap Desktop tab`,

  debian: `pocketlinux@android:~$ cat /etc/os-release
PRETTY_NAME="Debian GNU/Linux 12 (bookworm)"
NAME="Debian GNU/Linux"
VERSION_ID="12"
ID=debian

pocketlinux@android:~$ uname -m
aarch64

pocketlinux@android:~$ pocketlinux desktop --start
[ok] starting desktop session (no root)
[ok] display ready — tap Desktop tab`,
};

const distroNames = {
  ubuntu: "Ubuntu",
  debian: "Debian",
};

let currentMode = "terminal";
let currentDistro = "ubuntu";

const modeButtons = document.querySelectorAll(".seg-btn");
const distroButtons = document.querySelectorAll(".distro-pill");
const termOutput = document.getElementById("term-output");
const desktopDistroLabel = document.getElementById("desktop-distro-label");
const viewTerminal = document.getElementById("view-terminal");
const viewDesktop = document.getElementById("view-desktop");

function renderPreview() {
  termOutput.textContent = terminalSamples[currentDistro];
  desktopDistroLabel.textContent = distroNames[currentDistro];

  viewTerminal.classList.toggle("is-active", currentMode === "terminal");
  viewDesktop.classList.toggle("is-active", currentMode === "desktop");

  modeButtons.forEach((btn) => {
    const active = btn.dataset.mode === currentMode;
    btn.classList.toggle("is-active", active);
    btn.setAttribute("aria-selected", String(active));
  });

  distroButtons.forEach((btn) => {
    btn.classList.toggle("is-active", btn.dataset.distro === currentDistro);
  });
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
    renderPreview();
  });
});

renderPreview();
