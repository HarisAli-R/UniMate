# 🎓 UniMate – University Student Companion App

**Your University, Your Academics, One App.**

UniMate is an Android application designed to make university life easier by bringing essential academic tools, university resources and productivity features into one convenient platform.

The goal is to help students manage their academic activities, access university resources, organize schedules, track assignments and get assistance with their coursework.

> 🚧 **Project Status: Early Development (Pre-release v0.1.0)**
>
> UniMate is actively under development. Some features are available as prototypes, while others are planned for future releases.

---

## ✨ Features

### 📊 Student Dashboard
- Modern and clean student dashboard.
- Quick access to important academic features.
- Student profile and academic information.
- Centralized academic overview.

### 🏫 University Portal
- Access the university student portal inside the application.
- Convenient in-app browsing.
- Portal login and navigation support.
- Future improvements for secure portal integration.

### 📅 Smart Timetable
- Upload official university timetable PDFs.
- Process PDF documents locally on the device.
- Identify departments, degree programs, semesters and sections.
- Generate personalized weekly timetables.
- Planned AI-powered timetable extraction.
- Class reminders and notifications.

### 📚 Assignment Management
- Organize assignments and academic tasks.
- Track upcoming coursework and deadlines.
- Receive assignment reminders.
- Keep academic tasks organized.

### 🤖 AI Study Assistant
Planned academic assistance for different university assignment types:

- Written assignments and research reports.
- Programming assignments and debugging.
- Mathematics and numerical problems.
- Laboratory reports.
- Presentations and study notes.
- Concept explanations and learning support.

### 📈 GPA & CGPA Calculator
- Calculate semester GPA.
- Calculate cumulative CGPA.
- Organize academic results.

### 🔗 Google Classroom
- Planned Google Classroom integration.
- Access course information and assignments through supported Google services.
- Explore announcements and coursework.

---

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin | Android application development |
| Android Studio | Development environment |
| XML | User interface layouts |
| Android SDK | Android platform integration |
| Firebase Authentication | Student authentication |
| Cloud Firestore | Cloud database |
| Android WebView | In-app university portal |
| EncryptedSharedPreferences | Local encrypted data storage |
| Android PDF libraries | Local PDF reading and processing |
| Google ML Kit | Planned OCR for scanned timetable documents |

**Storage approach:** Firebase Storage is not currently included. Timetable PDFs and document processing are intended to remain local to the student's device.

Additional technologies and APIs may be introduced as development progresses.

---

## 📱 Platform Requirements

| Requirement | Details |
|---|---|
| Platform | Android |
| Minimum Android Version | Android 9 (API 28) |
| Programming Language | Kotlin |
| User Interface | XML |
| IDE | Android Studio |
| Package Name | `com.hx.unimate` |

---

## 🚀 Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/YOUR-USERNAME/UniMate.git
```

### 2. Open the project

Open Android Studio and select:

`File → Open → UniMate`

### 3. Configure Firebase

Some application features require Firebase configuration.

To configure your own Firebase project:

1. Open the [Firebase Console](https://console.firebase.google.com/).
2. Create a Firebase project.
3. Register an Android application using the package name `com.hx.unimate`.
4. Enable Firebase Authentication as required.
5. Configure Cloud Firestore.
6. Add your own `google-services.json` configuration file to the app module.
7. Configure appropriate Firestore security rules.

### 4. Build and run

Allow Gradle to synchronize, connect an Android device or emulator, and run the application.

---

## 🗺️ Development Roadmap

- [x] Initial Android project setup.
- [x] Initial dashboard interface.
- [x] University portal browsing prototype.
- [x] Attendance interface and data model.
- [x] Firebase authentication groundwork.
- [ ] Complete student authentication workflow.
- [ ] Improve university portal integration.
- [ ] Personalized timetable generation.
- [ ] Local PDF timetable processing.
- [ ] AI-powered timetable extraction.
- [ ] Assignment management and reminders.
- [ ] GPA/CGPA calculator.
- [ ] AI Study Assistant.
- [ ] Google Classroom integration.
- [ ] Final testing and production release.

*The roadmap may change as development progresses.*

---

## 🔐 Security and Privacy

UniMate is intended to handle student academic information responsibly.

- Never commit passwords, private keys, signing files or service-account credentials.
- Configure Firebase security rules to prevent unauthorized data access.
- Request only the permissions necessary for each feature.
- Keep personal academic information protected.
- Process timetable documents locally whenever possible.
- Use secure HTTPS connections for authentication and sensitive data transmission.

---

## 🤝 Contributions and Feedback

UniMate is an evolving project, and feedback is welcome.

Suggestions, bug reports and feature ideas can help improve the application.

You can contribute by:

- Reporting bugs through GitHub Issues.
- Suggesting new features.
- Improving existing code.
- Submitting pull requests.

---

## 📌 Project Information

| Detail | Information |
|---|---|
| Project Name | UniMate |
| Package Name | `com.hx.unimate` |
| Platform | Android |
| Programming Language | Kotlin |
| UI Technology | XML |
| Backend | Firebase |
| Current Version | v0.1.0 |
| Development Status | Early Development |
| Cloud File Storage | Not currently used |

---

## 📄 License

No open-source license has been selected yet. All rights are reserved by the project owner unless a license is added.

---

<p align="center">

**UniMate – Your University, Your Academics, One App.** 🎓

</p>
