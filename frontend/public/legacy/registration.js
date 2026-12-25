
/* Modern registration experience, based on the supplied React frontend's role-first flow and API contract. */
(function () {
  if (window.__geospatialsRegistrationInitialized) {
    if (typeof window.GEOSPATIALS_ENHANCE_MEDIA === "function") {
      window.GEOSPATIALS_ENHANCE_MEDIA();
    }
    return;
  }
  window.__geospatialsRegistrationInitialized = true;

  const API_BASE = (
  window.GEOSPATIALS_API_BASE ||
  "https://api.geospatials.org"
).replace(/\/$/, "");
  const modal = document.getElementById("reg-modal"),
    body = document.getElementById("reg-body"),
    foot = document.getElementById("reg-foot"),
    title = document.getElementById("reg-title"),
    sub = document.getElementById("reg-sub"),
    close = document.getElementById("reg-close");
  const roleDefs = {
    learner: {
      label: "Learner",
      summary:
        "Student, graduate or working professional who wants to learn.",
      endpoint: "learners",
      title: "Register as a learner",
      groups: [
        [
          "About you",
          [
            ["fullName", "Full name", "text", 1],
            ["email", "Email", "email", 1],
            ["phone", "Phone", "tel", 0],
          ],
        ],
        [
          "Your background",
          [
            [
              "currentStatus",
              "Current status",
              "select",
              1,
              [
                "UNDERGRADUATE|Undergraduate student",
                "POSTGRADUATE|Postgraduate student",
                "RESEARCH_SCHOLAR|Research scholar",
                "FACULTY|Faculty member",
                "WORKING_PROFESSIONAL|Working professional",
                "OTHER|Other",
              ],
            ],
            [
              "experienceLevel",
              "Geospatial experience",
              "select",
              1,
              [
                "BEGINNER|Beginner",
                "INTERMEDIATE|Intermediate",
                "ADVANCED|Advanced",
              ],
            ],
            [
              "institution",
              "College, university or organisation",
              "text",
              1,
            ],
            ["fieldOfStudy", "Field of study or work", "text", 0],
          ],
        ],
        [
          "Where you are based",
          [
            ["city", "City", "text", 1],
            ["state", "State", "text", 0],
            ["country", "Country", "text", 1, "India"],
          ],
        ],
        [
          "What you want to learn",
          [
            [
              "technologies",
              "Technologies you want to learn",
              "chips",
              1,
              "tech",
            ],
            [
              "learningMode",
              "How you want to learn",
              "select",
              1,
              ["ONLINE|Online", "OFFLINE|Offline", "HYBRID|Hybrid"],
            ],
            [
              "learningGoal",
              "Main goal",
              "select",
              1,
              [
                "START_CAREER|Start my geospatial career",
                "UPSKILL|Upskill in my current job",
                "CHANGE_FIELD|Move into geospatial from another field",
                "ACADEMIC_RESEARCH|Academic or research work",
              ],
            ],
          ],
        ],
      ],
    },
    expert: {
      label: "Individual Trainers",
      summary:
        "Trainer or industry practitioner who wants to teach and publish.",
      endpoint: "experts",
      title: "Register as an expert",
      groups: [
        [
          "About you",
          [
            ["fullName", "Full name", "text", 1],
            ["email", "Email", "email", 1],
            ["phone", "Phone", "tel", 0],
          ],
        ],
        [
          "Your practice",
          [
            ["designation", "Current designation", "text", 1],
            ["organisation", "Organisation", "text", 1],
            ["yearsOfExperience", "Years of experience", "number", 1],
            ["linkedinUrl", "LinkedIn profile", "url", 0],
            ["portfolioUrl", "Portfolio or website", "url", 0],
            ["bio", "Short bio", "textarea", 0],
          ],
        ],
        [
          "Where you are based",
          [
            ["city", "City", "text", 1],
            ["state", "State", "text", 0],
            ["country", "Country", "text", 1, "India"],
          ],
        ],
        [
          "What you can teach",
          [
            [
              "technologies",
              "Your areas of expertise",
              "chips",
              1,
              "tech",
            ],
            [
              "teachingFormats",
              "How you want to teach",
              "chips",
              1,
              [
                "COURSE|Courses",
                "BOOTCAMP|Bootcamps",
                "WORKSHOP|Workshops",
                "WEBINAR|Webinars",
                "LIVE_PROJECT|Live projects",
              ],
            ],
          ],
        ],
      ],
    },
    partner: {
      label: "Training Partner Organisations",
      summary:
        "Company, institution or agency that wants to hire or collaborate.",
      endpoint: "partners",
      title: "Register as a partner",
      groups: [
        [
          "Contact person",
          [
            ["fullName", "Full name", "text", 1],
            ["email", "Work email", "email", 1],
            ["phone", "Phone", "tel", 0],
          ],
        ],
        [
          "Your organisation",
          [
            ["organisationName", "Organisation name", "text", 1],
            [
              "organisationType",
              "Organisation type",
              "select",
              1,
              [
                "COMPANY|Company",
                "STARTUP|Startup",
                "GOVERNMENT|Government body",
                "ACADEMIC_INSTITUTION|College or university",
                "NGO|NGO or non-profit",
                "OTHER|Other",
              ],
            ],
            ["designation", "Your designation", "text", 1],
            ["website", "Website", "url", 0],
          ],
        ],
        [
          "Where you are based",
          [
            ["city", "City", "text", 1],
            ["state", "State", "text", 0],
            ["country", "Country", "text", 1, "India"],
          ],
        ],
        [
          "What you are looking for",
          [
            [
              "technologies",
              "Technologies your team works with",
              "chips",
              1,
              "tech",
            ],
            [
              "sectors",
              "Sectors you work in",
              "chips",
              1,
              [
                "URBAN_PLANNING|Urban planning",
                "AGRICULTURE|Agriculture",
                "POWER_UTILITIES|Power and utilities",
                "WATER_DRAINAGE|Water supply and drainage",
                "LAND_RECORDS|Land and property records",
                "INFRASTRUCTURE|Infrastructure",
                "FORESTRY_WILDLIFE|Forestry and wildlife",
                "ENVIRONMENT|Environment",
                "DISASTER_MANAGEMENT|Disaster management",
                "SMART_CITIES|Smart cities",
              ],
            ],
            [
              "opportunityTypes",
              "What you plan to offer",
              "chips",
              1,
              [
                "JOB|Jobs",
                "INTERNSHIP|Internships",
                "LIVE_PROJECT|Live projects",
                "CHALLENGE|Challenges",
                "CO_CREATE_TRAINING|Co-created training",
              ],
            ],
            ["hiringNeeds", "Skills or roles you need", "textarea", 0],
          ],
        ],
      ],
    },
  };
  roleDefs.organisation = {
    label: "Academia",
    summary:
      "College, university or institute partnering with GEOSPATIALS.",
    endpoint: "organisations",
    title: "Institution registration application",
    sub: "Share a few details about your institution and our team will review the application.",
    submitLabel: "Submit application",
    successTitle: "Application received",
    successCopy: "Our team will review your institution application and get in touch shortly.",
    groups: [
      [
        "Section A — Institution details",
        [
          ["institutionName", "Institution name", "text", 1],
          [
            "institutionType",
            "Institution type",
            "radios",
            1,
            [
              "COLLEGE|College",
              "UNIVERSITY|University",
              "DEEMED_UNIVERSITY|Deemed-to-be University",
              "POLYTECHNIC|Polytechnic / Diploma Institute",
              "RESEARCH_INSTITUTE|Research Institute",
              "TRAINING_INSTITUTE|Training / Skill Development Institute",
              "OTHER|Other",
            ],
          ],
          ["officialWebsite", "Official website", "url", 0],
          ["email", "Official email", "email", 1],
        ],
      ],
      [
        "Section B — Location",
        [
          ["country", "Country", "text", 1, "India"],
          ["state", "State", "text", 1],
          ["city", "City", "text", 1],
        ],
      ],
      [
        "Section C — Authorised representative",
        [
          ["fullName", "Authorised representative", "text", 1],
          [
            "designation",
            "Designation",
            "radios",
            1,
            [
              "PRINCIPAL_DIRECTOR|Principal / Director",
              "DEAN_HOD|Dean / Head of Department",
              "PLACEMENT_TRAINING_OFFICER|Placement / Training Officer",
              "FACULTY_COORDINATOR|Faculty Coordinator",
              "AUTHORISED_ADMINISTRATOR|Authorised Administrator",
              "OTHER|Other",
            ],
          ],
          ["phone", "Phone", "tel", 1],
        ],
      ],
      [
        "Section D — Collaboration interests",
        [
          [
            "collaborationInterests",
            "Select all that apply",
            "chips",
            1,
            [
              "INDUSTRIAL_TRAINING|Industrial Training",
              "WORKSHOPS_WEBINARS|Workshops & Webinars",
              "INTERNSHIPS_CAREER_OPPORTUNITIES|Internships & Career Opportunities",
              "INDUSTRY_ACADEMIA_COLLABORATION|Industry-Academia Collaboration",
              "GIS_REMOTE_SENSING_LAB|GIS / Remote Sensing Lab Setup",
              "RESEARCH_PROJECT_COLLABORATION|Research & Project Collaboration",
              "FACULTY_DEVELOPMENT_UPSKILLING|Faculty Development / Upskilling",
              "STUDENT_REGISTRATION_RESOURCES|Student Registration & Learning Resources",
            ],
          ],
          ["description", "Description", "textarea", 0],
        ],
      ],
    ],
  };
  const tech = [
    "GIS|GIS and spatial analysis",
    "REMOTE_SENSING|Remote sensing",
    "DRONE_UAV|Drone / UAV mapping",
    "PHOTOGRAMMETRY|Photogrammetry",
    "LIDAR|LiDAR and point clouds",
    "SURVEYING_GNSS|Surveying and GNSS",
    "GEOAI|GeoAI and machine learning",
    "WEB_GIS|Web GIS and spatial databases",
    "DIGITAL_TWINS|Digital twins",
  ];
  let selectedRole = null,
    previousFocus = null;
  const esc = (v) =>
    String(v ?? "").replace(
      /[&<>"']/g,
      (c) =>
        ({
          "&": "&amp;",
          "<": "&lt;",
          ">": "&gt;",
          '"': "&quot;",
          "'": "&#39;",
        })[c],
    );
  function open(role) {
    previousFocus = document.activeElement;
    modal.classList.add("open");
    modal.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
    if (role && roleDefs[role]) renderForm(role);
    else renderChoices();
  }
  function shut() {
    modal.classList.remove("open");
    modal.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
    if (previousFocus && previousFocus.focus) previousFocus.focus();
  }
  function renderChoices() {
    selectedRole = null;
    title.textContent = "Register your interest";
    sub.textContent = "Tell us how you would like to use GEOSPATIALS.";
    foot.hidden = true;
    body.innerHTML =
      '<div class="reg-roles">' +
      Object.entries(roleDefs)
        .map(
          ([k, r], i) =>
            '<button class="reg-role" type="button" data-choose="' +
            k +
            '"><span class="reg-role-badge" aria-hidden="true">' +
            String(i + 1).padStart(2, "0") +
            '</span><span class="reg-role-copy"><strong>' +
            r.label +
            "</strong><small>" +
            r.summary +
            '</small></span><span class="reg-role-arrow" aria-hidden="true">→</span></button>',
        )
        .join("") +
      "</div>";
  }
  function renderForm(key) {
    selectedRole = key;
    let r = roleDefs[key];
    title.textContent = r.title;
    sub.textContent =
      r.sub || "Takes about a minute. We will contact you before launch.";
    foot.hidden = false;
    foot.innerHTML =
      '<button class="btn o sm reg-back" type="button" id="reg-back">← Back</button><button class="btn sm" type="submit" form="role-form" id="reg-submit">' +
      (r.submitLabel || "Submit") +
      "</button>";
    let html = '<form id="role-form" novalidate><div id="reg-form-error"></div>';
    // Fields that should span the full form width for this role.
    let fullWidth = new Set([
      "institution",
      "fieldOfStudy",
      "bio",
      "portfolioUrl",
      "technologies",
      "teachingFormats",
      "sectors",
      "opportunityTypes",
      "hiringNeeds",
    ]);
    if (key === "organisation")
      [
        "institutionType",
        "officialWebsite",
        "designation",
        "collaborationInterests",
        "description",
      ].forEach((n) => fullWidth.add(n));
    r.groups.forEach((g, gi) => {
      html +=
        '<section class="reg-group"><h3>' +
        g[0] +
        '</h3><div class="reg-grid">';
      g[1].forEach((f) => {
        let [name, label, type, required, options] = f,
          full = fullWidth.has(name);
        html +=
          '<div class="reg-field ' +
          (full ? "reg-full" : "") +
          '"><label for="rf-' +
          name +
          '">' +
          label +
          (required ? ' <span style="color:#0a829b">*</span>' : "") +
          "</label>";
        if (type === "select") {
          let opts = options || [];
          html +=
            '<select id="rf-' +
            name +
            '" name="' +
            name +
            '" ' +
            (required ? "required" : "") +
            '><option value="">Select</option>' +
            opts
              .map((o) => {
                let [v, l] = o.split("|");
                return '<option value="' + v + '">' + l + "</option>";
              })
              .join("") +
            "</select>";
        } else if (type === "radios") {
          html +=
            '<fieldset class="reg-radio-group" aria-label="' +
            label +
            '">' +
            (options || [])
              .map((o) => {
                let [v, l] = o.split("|");
                return (
                  '<label class="reg-radio-option"><input type="radio" name="' +
                  name +
                  '" value="' +
                  v +
                  '"' +
                  (required ? " required" : "") +
                  '><span>' +
                  l +
                  "</span></label>"
                );
              })
              .join("") +
            "</fieldset>";
        } else if (type === "chips") {
          let opts =
  options === "tech"
    ? key === "learner"
      ? tech.filter((o) => !o.startsWith("DIGITAL_TWINS|"))
      : tech
    : options;
          html +=
            '<div class="reg-chips" data-chip-group="' +
            name +
            '">' +
            opts
              .map((o) => {
                let [v, l] = o.split("|");
                return (
                  '<button type="button" class="reg-chip" data-value="' +
                  v +
                  '" aria-pressed="false">' +
                  l +
                  "</button>"
                );
              })
              .join("") +
            '</div><input type="hidden" name="' +
            name +
            '" ' +
            (required ? "required" : "") +
            ' value="">';
        } else if (type === "textarea")
          html +=
            '<textarea id="rf-' +
            name +
            '" name="' +
            name +
            '" maxlength="600" ' +
            (required ? "required" : "") +
            "></textarea>";
        else
          html +=
            '<input id="rf-' +
            name +
            '" name="' +
            name +
            '" type="' +
            type +
            '" ' +
            (required ? "required" : "") +
            (type === "number" ? ' min="0" max="60"' : "") +
            (options && typeof options === "string"
              ? ' value="' + esc(options) + '"'
              : name === "country"
                ? ' value="India"'
                : "") +
            ">";
        html += "</div>";
      });
      html += "</div></section>";
    });
    html +=
      '<section class="reg-group"><h3>Stay in the loop</h3><label class="reg-check"><input type="checkbox" name="notifyOnLaunch" checked><span>Notify me when GEOSPATIALS launches.</span></label><label class="reg-check"><input type="checkbox" name="consentToContact" required><span>I agree to be contacted by Remosens Private Limited about GEOSPATIALS launch updates and early access. <b class="reg-required-tag">Required</b></span></label></section></form>';
    body.innerHTML = html;
  }
  body.addEventListener("click", (e) => {
    let choose = e.target.closest("[data-choose]");
    if (choose) {
      renderForm(choose.dataset.choose);
      return;
    }
    let chip = e.target.closest(".reg-chip");
    if (chip) {
      chip.setAttribute(
        "aria-pressed",
        chip.getAttribute("aria-pressed") !== "true",
      );
      let group = chip.closest("[data-chip-group]"),
        hidden = group.parentElement.querySelector("input[type=hidden]");
      hidden.value = [...group.querySelectorAll("[aria-pressed=true]")]
        .map((x) => x.dataset.value)
        .join(",");
      return;
    }
  });
  // The back button lives in the footer, outside the form body, so it needs
  // its own listener — clicks there never bubble up to the body handler.
  foot.addEventListener("click", (e) => {
    if (e.target.closest("#reg-back")) renderChoices();
  });
  body.addEventListener("submit", async (e) => {
    if (e.target.id !== "role-form") return;
    e.preventDefault();
    let form = e.target,
      r = roleDefs[selectedRole],
      submit = document.getElementById("reg-submit"),
      err = document.getElementById("reg-form-error");
    err.innerHTML = "";
    let invalid = form.querySelector(
      "input:not([type=hidden]):invalid,select:invalid,textarea:invalid",
    );
    let missingChip = [
      ...form.querySelectorAll("[data-chip-group]"),
    ].find(
      (g) =>
        g.parentElement.querySelector("input[type=hidden][required]") &&
        !g.querySelector("[aria-pressed=true]"),
    );
    if (invalid || missingChip) {
      if (missingChip) {
        err.innerHTML =
          '<div class="reg-banner">Please choose at least one option for ' +
          missingChip.dataset.chipGroup
            .replace(/([A-Z])/g, " $1")
            .trim()
            .toLowerCase() +
          ".</div>";
        missingChip.scrollIntoView({
          block: "center",
          behavior: "smooth",
        });
      } else {
        invalid.focus();
        err.innerHTML =
          '<div class="reg-banner">Please complete the required fields and check your consent.</div>';
      }
      return;
    }
    let payload = {};
    new FormData(form).forEach((v, k) => {
      if (k === "notifyOnLaunch" || k === "consentToContact")
        payload[k] = v === "on";
      else if (v !== "" && v != null) {
        let field = form.elements[k];
        if (field && field.type === "number") payload[k] = Number(v);
        else if (
          [
            "technologies",
            "sectors",
            "teachingFormats",
            "opportunityTypes",
            "collaborationInterests",
          ].includes(k)
        )
          payload[k] = String(v).split(",").filter(Boolean);
        else payload[k] = String(v).trim();
      }
    });
    payload.notifyOnLaunch = form.elements.notifyOnLaunch.checked;
    payload.consentToContact = form.elements.consentToContact.checked;
    submit.disabled = true;
    submit.textContent = "Registering…";
    let requestUrl = API_BASE + "/api/v1/registrations/" + r.endpoint;
    try {
      let response = await fetch(requestUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json",
        },
        body: JSON.stringify(payload),
      });
      let result = await response.json().catch(() => null);
      if (!response.ok) {
        console.error("[registration] Server rejected the submission", {
          url: requestUrl,
          status: response.status,
          message: result?.message || null,
          fieldErrors: result?.fieldErrors || null,
        });
        let message =
          result?.message ||
          "Something went wrong while saving your details. Try again in a moment.";
        throw new Error(message);
      }
      console.info("[registration] Submission accepted", {
        url: requestUrl,
        role: selectedRole,
      });
      title.textContent = r.successTitle || "You are on the list";
      sub.textContent = "Registration submitted successfully.";
      body.innerHTML =
        '<div class="reg-done"><span class="done-check">✓</span><p class="reg-done-lead">' +
        esc(result?.message || "Thanks for registering your interest.") +
        "</p><p>" +
        esc(
          r.successCopy ||
            "We will contact you with GEOSPATIALS launch updates and early access.",
        ) +
        '</p><button class="btn sm" id="reg-done-close">Done</button></div>';
      foot.hidden = true;
    } catch (error) {
      // TypeError from fetch means the request never completed (offline, DNS,
      // or a blocked CORS preflight). The browser cannot tell those apart, so
      // correlate with the Network tab and the backend logs.
      let isNetworkError = error instanceof TypeError;
      console.error(
        "[registration] Submission failed" +
          (isNetworkError
            ? " before receiving a response (network or CORS issue — check the Network tab and backend logs)"
            : ""),
        { url: requestUrl, role: selectedRole, error },
      );
      err.innerHTML =
        '<div class="reg-banner">' +
        esc(
          error && !isNetworkError && error.message
            ? error.message
            : "We could not reach the server. Check your connection and try again.",
        ) +
        "</div>";
      submit.disabled = false;
      submit.textContent = r.submitLabel || "Submit";
    }
  });
  close.addEventListener("click", shut);
  modal.addEventListener("mousedown", (e) => {
    if (e.target === modal) shut();
  });
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && modal.classList.contains("open")) shut();
  });
  body.addEventListener("click", (e) => {
    if (e.target.closest("#reg-done-close")) shut();
  });
  document.addEventListener(
    "click",
    (e) => {
      const a = e.target instanceof Element ? e.target.closest("[data-open-register]") : null;
      if (!a) return;
      e.preventDefault();
      let role = null;
      let requestedRole = (a.dataset.role || "").toLowerCase();
      let label = (a.textContent || "").toLowerCase();
      if (requestedRole === "organisation") role = "organisation";
      else if (requestedRole === "expert" || label.includes("expert"))
        role = "expert";
      else if (requestedRole === "partner" || label.includes("partner"))
        role = "partner";
      else if (requestedRole === "learner" || label.includes("learner"))
        role = "learner";
      open(role);
    },
    true,
  );
  // Replace vector placeholders with realistic, topic-matched imagery.
  const imgs = {
    sat: {
      src: "/images/earthToPartnerModify.png",
      alt: "Earth viewed from space",
    },
    drone: {
      src: "/images/updated_drone_image.webp",
      alt: "Drone flying above a landscape",
    },
    net: {
      src: "https://images.unsplash.com/photo-1521737711867-e3b97375f902?auto=format&fit=crop&w=1200&q=85",
      alt: "People collaborating across professional disciplines",
    },
    layers: {
      src: "/images/platform.jpg",
      alt: "Satellite imagery and Earth observation",
    },
    contour: {
      src: "https://images.unsplash.com/photo-1470770841072-f978cf4d019e?auto=format&fit=crop&w=1200&q=85",
      alt: "Terrain and landscape mapping",
    },
  };
  const commitImgs = [
    [
      "https://images.unsplash.com/photo-1523240795612-9a054b0db644?auto=format&fit=crop&w=900&q=80",
      "Expert-led learning",
    ],
    [
      "https://images.unsplash.com/photo-1508614589041-895b88991e3e?auto=format&fit=crop&w=900&q=80",
      "Drone field practice",
    ],
    [
      "https://images.unsplash.com/photo-1454165804606-c3d57bc86b40?auto=format&fit=crop&w=900&q=80",
      "Verified credentials and achievement",
    ],
    [
      "https://images.unsplash.com/photo-1460925895917-afdab827c52f?auto=format&fit=crop&w=900&q=80",
      "Portfolio and analytics",
    ],
    [
      "https://images.unsplash.com/photo-1521737711867-e3b97375f902?auto=format&fit=crop&w=900&q=80",
      "Industry collaboration",
    ],
    [
      "/images/quality.jpg",
      "Quality by design",
    ],
  ];
  const audienceImgs = [
    [
      "https://images.unsplash.com/photo-1523240795612-9a054b0db644?auto=format&fit=crop&w=900&q=80",
      "Students learning together",
    ],
    [
      "https://images.unsplash.com/photo-1551836022-d5d88e9218df?auto=format&fit=crop&w=900&q=80",
      "Professionals learning together",
    ],
    [
      "https://images.unsplash.com/photo-1521737711867-e3b97375f902?auto=format&fit=crop&w=900&q=80",
      "Experts collaborating",
    ],
  ];
  const contactImgs = [
    "/images/getInTouch.jpg",
    "/images/team.jpg",
    "/images/linkedin_image_update.jpg",
  ];
  const addRolePhotos = (selector, images) => {
    document.querySelectorAll(selector).forEach((card, index) => {
      if (card.querySelector(".role-photo")) return;
      const image = images[index];
      if (!image) return;
      const photo = document.createElement("div");
      photo.className = "role-photo";
      photo.innerHTML =
        '<img loading="lazy" src="' + image[0] + '" alt="' + image[1] + '">';
      card.prepend(photo);
    });
  };
  const enhanceMedia = () => {
    document.querySelectorAll("[data-art]").forEach((el) => {
      let im = imgs[el.dataset.art] || imgs.sat;
      el.innerHTML =
        '<img loading="lazy" src="' + im.src + '" alt="' + im.alt + '">';
    });
    document.querySelectorAll("#pil .tc").forEach((card, i) => {
      if (card.querySelector(".commit-photo")) return;
      let im = commitImgs[i];
      if (!im) return;
      let photo = document.createElement("div");
      photo.className = "commit-photo";
      photo.innerHTML =
        '<img loading="lazy" src="' + im[0] + '" alt="' + im[1] + '">';
      card.prepend(photo);
    });
    addRolePhotos("#about .roles3 .glass", audienceImgs);
    addRolePhotos("#who .roles3 .glass", [
      ["/images/learner.jpg", "Learner"],
      ["/images/trainer.jpg", "Trainer"],
      ["/images/partner.jpg", "Industry partner"],
    ]);
    document.querySelectorAll("#contact .ct .glass").forEach((card, i) => {
      if (card.querySelector(".contact-visual")) return;
      let photo = document.createElement("div");
      photo.className = "contact-visual" + (i === 2 ? " linkedin-visual" : "");
      photo.innerHTML =
        '<img loading="lazy" src="' + contactImgs[i] + '" alt="">';
      card.prepend(photo);
    });
    // Use a gentler scroll-led reveal, and remove cursor-driven camera movement that can feel disorienting.
    document
      .querySelectorAll(".rv")
      .forEach((el, i) =>
        el.style.setProperty(
          "--reveal-delay",
          Math.min(i % 4, 3) * 65 + "ms",
        ),
      );
  };
  window.GEOSPATIALS_ENHANCE_MEDIA = enhanceMedia;
  enhanceMedia();
})();
