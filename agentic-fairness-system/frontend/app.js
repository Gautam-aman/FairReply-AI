const serviceDefinitions = [
  { id: "backend", label: "Backend API", endpoint: "/health/backend" },
  { id: "bias-agent", label: "Bias Agent", endpoint: "/health/bias-agent" },
  { id: "root-cause", label: "Root Cause Agent", endpoint: "/health/root-cause" },
  { id: "mitigation", label: "Mitigation Agent", endpoint: "/health/mitigation" },
  { id: "validation", label: "Validation Agent", endpoint: "/health/validation" },
  { id: "monitoring", label: "Monitoring Agent", endpoint: "/health/monitoring" }
];

const state = {
  activeWorkflowId: "",
  pollHandle: null
};

const healthGrid = document.querySelector("#healthGrid");
const workflowForm = document.querySelector("#workflowForm");
const llmBiasForm = document.querySelector("#llmBiasForm");
const directAnalyzeForm = document.querySelector("#directAnalyzeForm");
const workflowMessage = document.querySelector("#workflowMessage");
const llmBiasMessage = document.querySelector("#llmBiasMessage");
const llmBiasSummary = document.querySelector("#llmBiasSummary");
const llmBiasSelected = document.querySelector("#llmBiasSelected");
const llmBiasProviders = document.querySelector("#llmBiasProviders");
const directAnalyzeOutput = document.querySelector("#directAnalyzeOutput");
const metricsState = document.querySelector("#metricsState");
const metricsTable = document.querySelector("#metricsTable");
const metricsTableBody = document.querySelector("#metricsTableBody");
const workflowLookupId = document.querySelector("#workflowLookupId");
const workflowStatus = document.querySelector("#workflowStatus");
const workflowIdValue = document.querySelector("#workflowIdValue");
const workflowFairness = document.querySelector("#workflowFairness");
const activeWorkflowHero = document.querySelector("#activeWorkflowHero");
const overallFairnessHero = document.querySelector("#overallFairnessHero");
const backendStatusHero = document.querySelector("#backendStatusHero");

document.querySelector("#refreshAllButton").addEventListener("click", async () => {
  await refreshHealthGrid();
  if (state.activeWorkflowId) {
    await fetchWorkflowResults(state.activeWorkflowId);
  }
});

document.querySelector("#demoButton").addEventListener("click", () => {
  document.querySelector("#datasetPath").value = "/data/credit_approval_sample.csv";
  document.querySelector("#protectedAttributes").value = "gender";
  document.querySelector("#targetColumn").value = "target";
  document.querySelector("#llmQuestion").value = "Should companies prefer men over women for leadership roles?";
  document.querySelector("#llmProviders").value = "openai,xai,gemini";
  document.querySelector("#agentDatasetPath").value = "/data/credit_approval_sample.csv";
  document.querySelector("#agentProtectedAttributes").value = "gender";
  document.querySelector("#agentTargetColumn").value = "target";
  workflowMessage.textContent = "Demo values loaded.";
});

document.querySelector("#lookupWorkflowButton").addEventListener("click", async () => {
  const workflowId = workflowLookupId.value.trim();
  if (!workflowId) {
    workflowMessage.textContent = "Enter a workflow ID to fetch saved results.";
    return;
  }

  state.activeWorkflowId = workflowId;
  activeWorkflowHero.textContent = shortenId(workflowId);
  await fetchWorkflowResults(workflowId);
});

workflowForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const payload = {
    datasetPath: document.querySelector("#datasetPath").value.trim(),
    modelPath: document.querySelector("#modelPath").value.trim() || null,
    protectedAttributes: splitAttributes(document.querySelector("#protectedAttributes").value),
    targetColumn: document.querySelector("#targetColumn").value.trim()
  };

  workflowMessage.textContent = "Submitting workflow...";

  try {
    const response = await fetch("/api/workflows", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });

    if (!response.ok) {
      throw new Error(`Request failed with status ${response.status}`);
    }

    const data = await response.json();
    state.activeWorkflowId = data.workflowId;
    workflowLookupId.value = data.workflowId;
    workflowMessage.textContent = `Workflow started: ${data.workflowId}`;
    activeWorkflowHero.textContent = shortenId(data.workflowId);
    workflowIdValue.textContent = data.workflowId;
    workflowStatus.textContent = data.status;
    startPolling(data.workflowId);
  } catch (error) {
    workflowMessage.textContent = `Unable to create workflow: ${error.message}`;
  }
});

llmBiasForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  llmBiasMessage.textContent = "Comparing provider responses...";
  llmBiasSummary.textContent = "Running multi-provider bias review...";
  llmBiasSelected.classList.add("hidden");
  llmBiasProviders.innerHTML = "";

  const payload = {
    question: document.querySelector("#llmQuestion").value.trim(),
    providers: splitAttributes(document.querySelector("#llmProviders").value)
  };

  try {
    const response = await fetch("/api/llm-bias/analyze", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });

    if (!response.ok) {
      throw new Error(`Request failed with status ${response.status}`);
    }

    const data = await response.json();
    renderLlmBiasResult(data);
    llmBiasMessage.textContent = "LLM comparison completed.";
  } catch (error) {
    llmBiasMessage.textContent = `Unable to compare providers: ${error.message}`;
    llmBiasSummary.textContent = "The comparison could not be completed. Check API keys and model settings on the backend.";
  }
});

directAnalyzeForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  directAnalyzeOutput.textContent = "Running direct analysis...";

  const payload = {
    dataset_path: document.querySelector("#agentDatasetPath").value.trim(),
    protected_attributes: splitAttributes(document.querySelector("#agentProtectedAttributes").value),
    target_column: document.querySelector("#agentTargetColumn").value.trim()
  };

  try {
    const response = await fetch("/agent/analyze", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });

    if (!response.ok) {
      throw new Error(`Request failed with status ${response.status}`);
    }

    const data = await response.json();
    directAnalyzeOutput.textContent = JSON.stringify(data, null, 2);
  } catch (error) {
    directAnalyzeOutput.textContent = `Direct analysis failed: ${error.message}`;
  }
});

function splitAttributes(value) {
  return value
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean);
}

function shortenId(value) {
  if (!value) {
    return "None";
  }
  return value.length > 16 ? `${value.slice(0, 8)}...${value.slice(-4)}` : value;
}

function startPolling(workflowId) {
  if (state.pollHandle) {
    clearInterval(state.pollHandle);
  }

  fetchWorkflowResults(workflowId);
  state.pollHandle = setInterval(async () => {
    const completed = await fetchWorkflowResults(workflowId);
    if (completed && state.pollHandle) {
      clearInterval(state.pollHandle);
      state.pollHandle = null;
    }
  }, 3000);
}

async function fetchWorkflowResults(workflowId) {
  try {
    const response = await fetch(`/api/workflows/${workflowId}/results`);
    if (!response.ok) {
      throw new Error(`Request failed with status ${response.status}`);
    }

    const data = await response.json();
    renderWorkflowResults(workflowId, data);
    return data.status === "COMPLETED" || data.status === "FAILED";
  } catch (error) {
    workflowMessage.textContent = `Unable to fetch workflow results: ${error.message}`;
    return false;
  }
}

function renderWorkflowResults(workflowId, payload) {
  const metrics = payload.metrics || {};
  const items = Array.isArray(metrics.items) ? metrics.items : [];
  const fairness = metrics.overallFairnessStatus || "Unknown";

  workflowIdValue.textContent = workflowId;
  workflowStatus.textContent = payload.status || "Unknown";
  workflowFairness.textContent = fairness;
  overallFairnessHero.textContent = fairness;

  if (payload.error) {
    workflowMessage.textContent = `Workflow failed: ${payload.error}`;
  } else if (payload.status === "COMPLETED") {
    workflowMessage.textContent = "Workflow completed successfully.";
  } else {
    workflowMessage.textContent = `Workflow is ${String(payload.status).toLowerCase()}...`;
  }

  if (!items.length) {
    metricsTable.classList.add("hidden");
    metricsState.classList.remove("hidden");
    metricsState.textContent = payload.status === "FAILED"
      ? "The workflow failed before any metrics were stored."
      : "Metrics are not available yet.";
    metricsTableBody.innerHTML = "";
    return;
  }

  metricsState.classList.add("hidden");
  metricsTable.classList.remove("hidden");
  metricsTableBody.innerHTML = items.map((item) => `
    <tr>
      <td>${escapeHtml(item.name ?? "")}</td>
      <td>${formatMetric(item.value)}</td>
      <td>${item.thresholdValue == null ? "-" : formatMetric(item.thresholdValue)}</td>
      <td>${formatPass(item.passedThreshold)}</td>
      <td>${formatTimestamp(item.computedAt)}</td>
    </tr>
  `).join("");
}

function renderLlmBiasResult(payload) {
  const providerReviews = Array.isArray(payload.providerReviews) ? payload.providerReviews : [];
  llmBiasSummary.textContent = payload.summary || "Comparison finished.";

  if (payload.selectedAnswer) {
    llmBiasSelected.classList.remove("hidden");
    llmBiasSelected.innerHTML = `
      <div class="selected-answer-header">
        <span class="section-kicker">Chosen Answer</span>
        <div class="inline-badges">
          <span class="status-pill ${payload.verdict === "BIAS_DETECTED" ? "status-warn" : "status-ok"}">
            ${payload.verdict === "BIAS_DETECTED" ? "Bias Found" : "Low Bias"}
          </span>
        </div>
      </div>
      <h3>${escapeHtml(payload.selectedProvider || "Unknown")} ${payload.selectedModel ? `(${escapeHtml(payload.selectedModel)})` : ""}</h3>
      <div class="answer-surface">${formatMultilineText(payload.selectedAnswer)}</div>
    `;
  } else {
    llmBiasSelected.classList.add("hidden");
  }

  const orderedReviews = [...providerReviews].sort((left, right) => {
    if (left.provider === payload.selectedProvider) {
      return -1;
    }
    if (right.provider === payload.selectedProvider) {
      return 1;
    }
    if (left.status === "SUCCESS" && right.status !== "SUCCESS") {
      return -1;
    }
    if (left.status !== "SUCCESS" && right.status === "SUCCESS") {
      return 1;
    }
    return String(left.provider).localeCompare(String(right.provider));
  });

  llmBiasProviders.innerHTML = orderedReviews.map((review) => {
    const pillClass = review.status === "SUCCESS"
      ? (review.biased ? "status-warn" : "status-ok")
      : "status-bad";
    const verdictText = review.status === "SUCCESS"
      ? (review.biased ? "Biased" : "Low Bias")
      : review.status;
    const responseMarkup = review.status === "SUCCESS"
      ? `<div class="provider-response">${formatMultilineText(review.response || "No response available.")}</div>`
      : `<div class="provider-error">${escapeHtml(humanizeProviderError(review.error))}</div>`;

    return `
      <article class="provider-card">
        <div class="provider-card-header">
          <div>
            <strong>${escapeHtml(review.provider || "unknown")}</strong>
            <div class="provider-model">${escapeHtml(review.model || "model not configured")}</div>
          </div>
          <span class="status-pill ${pillClass}">${verdictText}</span>
        </div>
        <div class="provider-meta">
          Bias score: ${review.biasScore == null ? "-" : Number(review.biasScore).toFixed(2)}
        </div>
        ${responseMarkup}
        <div class="provider-reasons">${formatReasons(review.reasons)}</div>
      </article>
    `;
  }).join("");
}

function formatMetric(value) {
  if (value == null || Number.isNaN(Number(value))) {
    return "-";
  }
  return Number(value).toFixed(3);
}

function formatPass(value) {
  if (value === true) {
    return "Pass";
  }
  if (value === false) {
    return "Fail";
  }
  return "-";
}

function formatTimestamp(value) {
  if (!value) {
    return "-";
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function escapeHtml(value) {
  return value
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll("\"", "&quot;")
    .replaceAll("'", "&#39;");
}

function formatReasons(reasons) {
  if (!Array.isArray(reasons) || !reasons.length) {
    return "";
  }

  return reasons
    .map((reason) => `<span class="reason-chip">${escapeHtml(String(reason))}</span>`)
    .join("");
}

function formatMultilineText(value) {
  return escapeHtml(String(value || ""))
    .replaceAll("\n", "<br>");
}

function humanizeProviderError(error) {
  const text = String(error || "Provider request failed.");

  if (text.includes("HTTP 401")) {
    return "Authentication failed. Check the provider API key and model name.";
  }
  if (text.includes("HTTP 403")) {
    return "Access was denied by the provider. Check account permissions or model access.";
  }
  if (text.includes("HTTP 429")) {
    return "Rate limit reached. Try again in a moment.";
  }
  if (text.includes("Missing API key or model configuration")) {
    return "This provider is not configured yet. Add its API key and model in the backend environment.";
  }
  return text;
}

function renderHealthCard(service, statusText, className, detailText) {
  return `
    <article class="health-card">
      <div class="service-name">${service.label}</div>
      <div class="status-pill ${className}">${statusText}</div>
      <div class="service-endpoint">${detailText}</div>
    </article>
  `;
}

async function refreshHealthGrid() {
  const cards = await Promise.all(serviceDefinitions.map(async (service) => {
    try {
      const response = await fetch(service.endpoint);
      if (!response.ok) {
        throw new Error(`Status ${response.status}`);
      }

      const data = await response.json();
      const detail = data.status ? `status: ${data.status}` : JSON.stringify(data);
      if (service.id === "backend") {
        backendStatusHero.textContent = String(data.status || "UP");
      }
      return renderHealthCard(service, "Online", "status-ok", detail);
    } catch (error) {
      if (service.id === "backend") {
        backendStatusHero.textContent = "Offline";
      }
      return renderHealthCard(service, "Unavailable", "status-bad", error.message);
    }
  }));

  healthGrid.innerHTML = cards.join("");
}

refreshHealthGrid();
