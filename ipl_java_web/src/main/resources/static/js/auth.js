function setActiveTab(tab) {
  const loginTab = document.getElementById("tab-login");
  const signupTab = document.getElementById("tab-signup");
  const loginForm = document.getElementById("login-form");
  const signupForm = document.getElementById("signup-form");

  const isLogin = tab === "login";
  loginTab.classList.toggle("active", isLogin);
  signupTab.classList.toggle("active", !isLogin);
  loginForm.classList.toggle("active", isLogin);
  signupForm.classList.toggle("active", !isLogin);
  clearMessage();
}

function showMessage(message, type) {
  const box = document.getElementById("auth-message");
  box.textContent = message;
  box.classList.remove("error", "success");
  if (type) {
    box.classList.add(type);
  }
}

function clearMessage() {
  showMessage("", "");
}

async function authApi(path, payload) {
  const response = await fetch(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });

  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data.error || "Request failed.");
  }
  return data;
}

async function redirectIfLoggedIn() {
  try {
    const response = await fetch("/api/auth/me");
    const data = await response.json();
    if (data.authenticated) {
      window.location.href = "/dashboard.html";
    }
  } catch (error) {
    // Keep user on login page if check fails.
  }
}

function bindLoginForm() {
  const form = document.getElementById("login-form");
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearMessage();

    const username = document.getElementById("login-username").value.trim();
    const password = document.getElementById("login-password").value;

    try {
      const result = await authApi("/api/auth/login", { username, password });
      showMessage(result.message || "Login successful.", "success");
      window.location.href = "/dashboard.html";
    } catch (error) {
      showMessage(error.message, "error");
    }
  });
}

function bindSignupForm() {
  const form = document.getElementById("signup-form");
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearMessage();

    const username = document.getElementById("signup-username").value.trim();
    const email = document.getElementById("signup-email").value.trim();
    const password = document.getElementById("signup-password").value;
    const confirmPassword = document.getElementById("signup-confirm").value;

    if (password !== confirmPassword) {
      showMessage("Password and confirm password must match.", "error");
      return;
    }

    try {
      const result = await authApi("/api/auth/signup", { username, email, password });
      showMessage(result.message || "Account created.", "success");
      window.location.href = "/dashboard.html";
    } catch (error) {
      showMessage(error.message, "error");
    }
  });
}

function boot() {
  document.getElementById("tab-login").addEventListener("click", () => setActiveTab("login"));
  document.getElementById("tab-signup").addEventListener("click", () => setActiveTab("signup"));
  bindLoginForm();
  bindSignupForm();
  redirectIfLoggedIn();
}

boot();
