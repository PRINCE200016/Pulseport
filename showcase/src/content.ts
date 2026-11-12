/**
 * All copy of the showcase, English and Hindi side by side. Only what the product really does:
 * no invented customers, numbers or ratings. Screenshot keys match scripts/capture.mjs.
 */
export type L = { en: string; hi: string };
export type Device = 'desktop' | 'mobile';
/** One screenshot: shots/<key>-desktop.webp and/or shots/<key>-mobile.webp */
export type Shot = { key: string; label: L; devices: Device[] };
export type Feature = { id: string; eyebrow: L; title: L; problem: L; what: L; outcome: L; shots: Shot[] };
export type TourStep = { time: L; title: L; text: L; shot: Shot; device: Device };

const s = (key: string, en: string, hi: string, devices: Device[] = ['desktop', 'mobile']): Shot => ({ key, label: { en, hi }, devices });

export const nav: Record<string, L> = {
  tour: { en: 'Product tour', hi: 'प्रोडक्ट टूर' },
  features: { en: 'Features', hi: 'फ़ीचर' },
  trust: { en: 'Data safety', hi: 'डेटा सुरक्षा' },
  faq: { en: 'FAQ', hi: 'सवाल' },
  demo: { en: 'Book a free demo', hi: 'फ़्री डेमो बुक करें' },
  app: { en: 'Open the app', hi: 'ऐप खोलें' },
};

export const hero = {
  kicker: { en: 'Gym management for Indian gyms', hi: 'भारतीय जिम के लिए जिम मैनेजमेंट' },
  title: { en: 'Run every branch from one place. Keep members coming back.', hi: 'हर ब्रांच एक जगह से चलाएँ। मेंबर को बार-बार वापस लाएँ।' },
  sub: {
    en: 'Memberships, renewals, attendance and profit on your phone, and a member app in Hindi and English that makes training a habit.',
    hi: 'मेंबरशिप, रिन्यूअल, हाज़िरी और मुनाफ़ा आपके फ़ोन पर, और हिंदी-इंग्लिश में एक मेंबर ऐप जो ट्रेनिंग को आदत बना दे।',
  },
  cta: { en: 'Book a free demo', hi: 'फ़्री डेमो बुक करें' },
  secondary: { en: 'See it in action', hi: 'काम करते देखें' },
  whatsappText: { en: 'Hi! I own a gym and would like a free demo of SYNO.', hi: 'नमस्ते! मेरा जिम है और मुझे SYNO का फ़्री डेमो चाहिए।' },
  mailSubject: { en: 'SYNO demo request', hi: 'SYNO डेमो अनुरोध' },
  mailBody: {
    en: 'Hi,\n\nI would like a free demo of SYNO.\n\nGym name:\nCity:\nNumber of branches:\nNumber of members (about):\nA good day and time for the demo:\nPhone (optional):\n\nThanks',
    hi: 'नमस्ते,\n\nमुझे SYNO का फ़्री डेमो चाहिए।\n\nजिम का नाम:\nशहर:\nब्रांच की संख्या:\nमेंबर की संख्या (लगभग):\nडेमो के लिए अच्छा दिन और समय:\nफ़ोन (वैकल्पिक):\n\nधन्यवाद',
  },
  facts: [
    { en: 'Android app and web', hi: 'Android ऐप और वेब' },
    { en: 'Hindi and English', hi: 'हिंदी और इंग्लिश' },
    { en: 'One branch or many', hi: 'एक ब्रांच या कई' },
  ] as L[],
};

/** The guided tour: an owner's day, with the matching screen beside each step. */
export const tour = {
  title: { en: 'A day at your gym, with SYNO', hi: 'SYNO के साथ आपके जिम का एक दिन' },
  sub: { en: 'From the first check-in to the evening numbers.', hi: 'पहली चेक-इन से शाम के हिसाब तक।' },
  steps: [
    {
      time: { en: '6:00 am', hi: 'सुबह 6:00' },
      title: { en: 'Members check themselves in', hi: 'मेंबर ख़ुद चेक-इन करते हैं' },
      text: {
        en: 'Members slide to punch in on their phone or scan the QR at the desk. The front desk sees who is inside and who came today, without a register.',
        hi: 'मेंबर फ़ोन पर स्लाइड करके पंच इन करते हैं या डेस्क का QR स्कैन करते हैं। फ़्रंट डेस्क बिना रजिस्टर के देखता है कि कौन अंदर है और आज कौन आया।',
      },
      shot: s('admin-today', 'Front desk', 'फ़्रंट डेस्क'),
      device: 'desktop',
    },
    {
      time: { en: '10:00 am', hi: 'सुबह 10:00' },
      title: { en: 'New people join by QR', hi: 'नए लोग QR से जुड़ते हैं' },
      text: {
        en: 'Someone scans your branch QR and fills in their details. You approve with a plan and payment in one step, and the receipt is ready to share.',
        hi: 'कोई ब्रांच का QR स्कैन करके अपनी जानकारी भरता है। आप एक ही बार में प्लान और पेमेंट के साथ मंज़ूर करते हैं, और रसीद भेजने के लिए तैयार है।',
      },
      shot: s('owner-approvals', 'Approvals', 'मंज़ूरी'),
      device: 'desktop',
    },
    {
      time: { en: '1:00 pm', hi: 'दोपहर 1:00' },
      title: { en: 'Renewals, before they slip', hi: 'रिन्यूअल, छूटने से पहले' },
      text: {
        en: 'Everyone ending today, in 3 days or in 7, on one screen. Renew the same plan in one tap or send a WhatsApp reminder in their language.',
        hi: 'आज, 3 दिन या 7 दिन में ख़त्म होने वाले सब एक स्क्रीन पर। एक टैप में वही प्लान रिन्यू करें या उनकी भाषा में WhatsApp याद भेजें।',
      },
      shot: s('owner-renewals', 'Renewals', 'रिन्यूअल'),
      device: 'desktop',
    },
    {
      time: { en: '7:00 pm', hi: 'शाम 7:00' },
      title: { en: 'Members log their workout in 3 taps', hi: 'मेंबर 3 टैप में वर्कआउट लॉग करते हैं' },
      text: {
        en: 'After training, members pick the body parts, the time and how hard it was. They see their streak and level grow, and a reason to come back tomorrow.',
        hi: 'ट्रेनिंग के बाद मेंबर बॉडी पार्ट, समय और मेहनत चुनते हैं। उनकी स्ट्रीक और लेवल बढ़ता है, और कल वापस आने की वजह मिलती है।',
      },
      shot: s('member-quicklog', '3-tap workout log', '3 टैप वर्कआउट लॉग', ['mobile']),
      device: 'mobile',
    },
    {
      time: { en: '10:00 pm', hi: 'रात 10:00' },
      title: { en: 'Your numbers, ready', hi: 'आपका हिसाब, तैयार' },
      text: {
        en: 'What came in today and this month, what you spent and what is left as profit, for every branch. On the 1st, the monthly report arrives by email.',
        hi: 'आज और इस महीने कितना आया, कितना ख़र्च हुआ और कितना मुनाफ़ा बचा, हर ब्रांच के लिए। 1 तारीख़ को मासिक रिपोर्ट ईमेल पर आती है।',
      },
      shot: s('owner-money', 'Money and profit', 'कमाई और मुनाफ़ा'),
      device: 'desktop',
    },
  ] as TourStep[],
};

export const features: Feature[] = [
  {
    id: 'money',
    eyebrow: { en: 'Money', hi: 'कमाई' },
    title: { en: 'See profit, not just collections', hi: 'सिर्फ़ कमाई नहीं, मुनाफ़ा देखें' },
    problem: { en: 'Cash, UPI and notebooks make it hard to know what the gym really earns.', hi: 'कैश, UPI और कॉपी से पता नहीं चलता कि जिम असल में कितना कमाता है।' },
    what: {
      en: 'Every payment is recorded with its mode and a receipt number. Add rent, salaries and bills as expenses; SYNO shows profit per month and per branch, with an Excel export.',
      hi: 'हर पेमेंट मोड और रसीद नंबर के साथ दर्ज होता है। किराया, वेतन और बिल ख़र्च में जोड़ें; SYNO हर महीने और हर ब्रांच का मुनाफ़ा दिखाता है, Excel के साथ।',
    },
    outcome: { en: 'You know which branch makes money and where it goes.', hi: 'आपको पता रहता है कि कौन सी ब्रांच कमा रही है और पैसा कहाँ जा रहा है।' },
    shots: [s('owner-money', 'Money', 'कमाई'), s('owner-expenses', 'Expenses', 'ख़र्च'), s('owner-dashboard', 'Dashboard', 'डैशबोर्ड')],
  },
  {
    id: 'members',
    eyebrow: { en: 'Members', hi: 'मेंबर' },
    title: { en: 'Memberships that renew themselves', hi: 'मेंबरशिप जो अपने आप रिन्यू हों' },
    problem: { en: 'Renewals are missed, payments are chased and paper registers get lost.', hi: 'रिन्यूअल छूट जाते हैं, पेमेंट के पीछे भागना पड़ता है और रजिस्टर खो जाते हैं।' },
    what: {
      en: 'Members join by scanning your QR and wait for approval. Add members at the desk, renew in one tap, freeze when they travel, and share receipts as PDF. Import existing members from Excel.',
      hi: 'मेंबर QR स्कैन करके जुड़ते हैं और मंज़ूरी का इंतज़ार करते हैं। डेस्क पर मेंबर जोड़ें, एक टैप में रिन्यू, बाहर जाएँ तो फ़्रीज़, और रसीद PDF में भेजें। पुराने मेंबर Excel से लाएँ।',
    },
    outcome: { en: 'Fewer lapsed members and no paperwork.', hi: 'कम मेंबर छूटते हैं और काग़ज़ का काम नहीं।' },
    shots: [
      s('owner-members', 'Members', 'मेंबर'),
      s('owner-member-add', 'Add member', 'मेंबर जोड़ें'),
      s('owner-renewals', 'Renewals', 'रिन्यूअल'),
      s('owner-import', 'Import', 'इम्पोर्ट', ['desktop']),
    ],
  },
  {
    id: 'attendance',
    eyebrow: { en: 'Attendance', hi: 'हाज़िरी' },
    title: { en: 'Know who is slipping away', hi: 'जानें कौन जिम से दूर हो रहा है' },
    problem: { en: 'Members quietly stop coming, and you notice only when they do not renew.', hi: 'मेंबर चुपचाप आना बंद कर देते हैं, और पता तब चलता है जब वे रिन्यू नहीं करते।' },
    what: {
      en: 'Punch-in from the app, a QR at the desk, or a check-in by staff. An optional punch-in area stops check-ins from home. A list shows who has not come for 7 days.',
      hi: 'ऐप से पंच-इन, डेस्क पर QR, या स्टाफ़ से चेक-इन। पंच-इन क्षेत्र घर से चेक-इन रोकता है। एक लिस्ट दिखाती है कि 7 दिन से कौन नहीं आया।',
    },
    outcome: { en: 'You can call them before they quit.', hi: 'छोड़ने से पहले आप उन्हें फ़ोन कर सकते हैं।' },
    shots: [s('owner-attendance', 'Attendance', 'हाज़िरी'), s('admin-qr', 'Punch-in QR', 'पंच-इन QR')],
  },
  {
    id: 'branches',
    eyebrow: { en: 'Branches and staff', hi: 'ब्रांच और स्टाफ़' },
    title: { en: 'Grow branches without losing control', hi: 'कंट्रोल खोए बिना ब्रांच बढ़ाएँ' },
    problem: { en: 'With more branches, you depend on phone calls to know what is happening.', hi: 'ज़्यादा ब्रांच होने पर हाल जानने के लिए फ़ोन पर निर्भर रहना पड़ता है।' },
    what: {
      en: 'Each branch admin signs in with a staff ID and sees only their branch. You see every branch, or all together. Plans can be for one branch or all.',
      hi: 'हर ब्रांच एडमिन स्टाफ़ ID से लॉगिन करता है और सिर्फ़ अपनी ब्रांच देखता है। आप हर ब्रांच देखते हैं, या सब एक साथ। प्लान एक ब्रांच के लिए या सभी के लिए हो सकते हैं।',
    },
    outcome: { en: 'One view of the whole business, from your phone.', hi: 'पूरे बिज़नेस का एक नज़ारा, आपके फ़ोन पर।' },
    shots: [s('owner-branches', 'Branches', 'ब्रांच'), s('owner-staff', 'Branch admins', 'ब्रांच एडमिन'), s('admin-login', 'Staff ID sign-in', 'स्टाफ़ ID लॉगिन', ['mobile'])],
  },
  {
    id: 'classes',
    eyebrow: { en: 'Classes, PT and enquiries', hi: 'क्लास, PT और पूछताछ' },
    title: { en: 'Fill classes and turn enquiries into members', hi: 'क्लास भरें और पूछताछ को मेंबर बनाएँ' },
    problem: { en: 'Class bookings, PT sessions and walk-in enquiries live in different notebooks.', hi: 'क्लास बुकिंग, PT सेशन और पूछताछ अलग-अलग कॉपियों में रहती हैं।' },
    what: {
      en: 'Weekly classes with booking and waitlist, PT packages with sessions left, trial passes, and a gym page where new people send an enquiry you can follow up.',
      hi: 'बुकिंग और वेटलिस्ट वाली हफ़्तेवार क्लास, बचे सेशन वाले PT पैकेज, ट्रायल पास, और एक जिम पेज जहाँ नए लोग पूछताछ भेजते हैं जिसका आप फ़ॉलो-अप कर सकें।',
    },
    outcome: { en: 'More of the people who ask end up joining.', hi: 'पूछने वाले ज़्यादा लोग जुड़ते हैं।' },
    shots: [
      s('owner-classes', 'Classes', 'क्लास'),
      s('owner-training', 'Personal training', 'पर्सनल ट्रेनिंग'),
      s('owner-enquiries', 'Enquiries', 'पूछताछ'),
      s('public-gym-page', 'Gym page', 'जिम पेज', ['mobile']),
    ],
  },
  {
    id: 'whatsapp',
    eyebrow: { en: 'Reminders', hi: 'याद दिलाना' },
    title: { en: 'Reminders in one tap, in their language', hi: 'एक टैप में याद, उनकी भाषा में' },
    problem: { en: 'Typing the same renewal message to every member takes hours.', hi: 'हर मेंबर को एक ही संदेश टाइप करने में घंटों लगते हैं।' },
    what: {
      en: 'Ready messages for renewals, birthdays and members who stopped coming, sent from your own WhatsApp. Members also get app notifications for renewals and classes.',
      hi: 'रिन्यूअल, जन्मदिन और न आने वाले मेंबर के लिए तैयार संदेश, आपके अपने WhatsApp से। मेंबर को रिन्यूअल और क्लास की ऐप सूचनाएँ भी मिलती हैं।',
    },
    outcome: { en: 'Members hear from you at the right time, without extra work.', hi: 'मेंबर को सही समय पर आपकी बात पहुँचती है, बिना अतिरिक्त काम के।' },
    shots: [s('owner-whatsapp', 'WhatsApp reminders', 'WhatsApp याद'), s('member-notifications', 'Notifications', 'सूचनाएँ', ['mobile'])],
  },
  {
    id: 'reports',
    eyebrow: { en: 'Reports', hi: 'रिपोर्ट' },
    title: { en: 'The numbers come to you', hi: 'हिसाब ख़ुद आप तक आता है' },
    problem: { en: 'Month-end means hours of counting from registers and phones.', hi: 'महीने के आख़िर में रजिस्टर और फ़ोन से घंटों गिनती।' },
    what: {
      en: 'Excel exports of members, payments and attendance, and a monthly PDF by email on the 1st with money, members, renewals and attendance for every branch.',
      hi: 'मेंबर, पेमेंट और हाज़िरी के Excel, और हर 1 तारीख़ को ईमेल पर हर ब्रांच की कमाई, मेंबर, रिन्यूअल और हाज़िरी की PDF।',
    },
    outcome: { en: 'Month-end takes minutes.', hi: 'महीने का हिसाब मिनटों में।' },
    shots: [s('owner-reports', 'Reports', 'रिपोर्ट'), s('owner-monthly-report', 'Monthly report', 'मासिक रिपोर्ट')],
  },
  {
    id: 'member-app',
    eyebrow: { en: 'Member app', hi: 'मेंबर ऐप' },
    title: { en: 'An app your members actually open', hi: 'ऐसा ऐप जिसे मेंबर सच में खोलते हैं' },
    problem: { en: 'Members lose motivation after the first few weeks.', hi: 'शुरू के कुछ हफ़्तों बाद मेंबर का जोश कम हो जाता है।' },
    what: {
      en: 'Today rings, streaks and levels; a 3-tap workout log; body balance that shows which parts they are missing; the coach’s workout and diet plan; class booking and receipts. No typing.',
      hi: 'आज की रिंग, स्ट्रीक और लेवल; 3 टैप वर्कआउट लॉग; बॉडी बैलेंस जो छूटे हुए हिस्से दिखाए; कोच का वर्कआउट और डाइट प्लान; क्लास बुकिंग और रसीद। कोई टाइपिंग नहीं।',
    },
    outcome: { en: 'Members build a habit, and members with a habit renew.', hi: 'मेंबर की आदत बनती है, और आदत वाले मेंबर रिन्यू करते हैं।' },
    shots: [
      s('member-today', 'Today', 'आज', ['mobile']),
      s('member-quicklog', '3-tap log', '3 टैप लॉग', ['mobile']),
      s('member-balance', 'Body balance', 'बॉडी बैलेंस', ['mobile']),
      s('member-stats', 'Level and XP', 'लेवल और XP', ['mobile']),
      s('member-journey', 'Workout plan', 'वर्कआउट प्लान', ['mobile']),
      s('member-diet', 'Diet plan', 'डाइट प्लान', ['mobile']),
      s('member-classes', 'Class booking', 'क्लास बुकिंग', ['mobile']),
      s('member-membership', 'Membership', 'मेंबरशिप', ['mobile']),
    ],
  },
  {
    id: 'pulsy',
    eyebrow: { en: 'Pulsy, the AI buddy', hi: 'Pulsy, AI दोस्त' },
    title: { en: 'A coach in every member’s pocket', hi: 'हर मेंबर की जेब में एक कोच' },
    problem: { en: 'Trainers cannot follow up with every member every week.', hi: 'ट्रेनर हर हफ़्ते हर मेंबर से बात नहीं कर सकते।' },
    what: {
      en: 'Members chat with Pulsy about food, workouts and progress, in Hindi or English. Each week and month Pulsy sends a report: what went well, what held them back and three things to fix.',
      hi: 'मेंबर खाने, वर्कआउट और प्रगति पर Pulsy से हिंदी या इंग्लिश में बात करते हैं। हर हफ़्ते और महीने Pulsy रिपोर्ट भेजता है: क्या अच्छा रहा, क्या रुकावट बनी और सुधारने की तीन बातें।',
    },
    outcome: { en: 'Every member gets regular feedback, without more staff.', hi: 'बिना नए स्टाफ़ के हर मेंबर को नियमित सलाह।' },
    shots: [s('member-chat', 'Chat', 'चैट', ['mobile']), s('member-reports', 'My reports', 'मेरी रिपोर्ट', ['mobile']), s('member-report', 'A weekly report', 'हफ़्ते की रिपोर्ट', ['mobile'])],
  },
  {
    id: 'languages',
    eyebrow: { en: 'Hindi, English, dark mode', hi: 'हिंदी, इंग्लिश, डार्क मोड' },
    title: { en: 'Comfortable for every member', hi: 'हर मेंबर के लिए आसान' },
    problem: { en: 'Not every member is comfortable with an English-only app.', hi: 'हर मेंबर सिर्फ़ इंग्लिश ऐप में सहज नहीं होता।' },
    what: { en: 'Every screen works in Hindi and English, in light and dark mode. Each person picks their own.', hi: 'हर स्क्रीन हिंदी और इंग्लिश में, लाइट और डार्क मोड में चलती है। हर व्यक्ति अपनी पसंद चुनता है।' },
    outcome: { en: 'Members of every age can use it.', hi: 'हर उम्र के मेंबर इसे चला सकते हैं।' },
    shots: [
      s('hi-member-today', 'Hindi, dark', 'हिंदी, डार्क', ['mobile']),
      s('hi-owner-dashboard', 'Hindi', 'हिंदी'),
      s('dark-owner-money', 'Dark mode', 'डार्क मोड'),
    ],
  },
];

export const india = {
  title: { en: 'Built for Indian gyms', hi: 'भारतीय जिम के लिए बना' },
  items: [
    { title: { en: 'UPI and cash', hi: 'UPI और कैश' }, text: { en: 'Payment modes as your desk takes them, with receipt numbers.', hi: 'पेमेंट मोड जैसे आपका डेस्क लेता है, रसीद नंबर के साथ।' } },
    { title: { en: 'WhatsApp', hi: 'WhatsApp' }, text: { en: 'Reminders go from your own WhatsApp, in the member’s language.', hi: 'याद आपके अपने WhatsApp से, मेंबर की भाषा में।' } },
    { title: { en: 'Hindi first-class', hi: 'हिंदी पूरी तरह' }, text: { en: 'Not a translation layer: every screen is designed for Hindi too.', hi: 'सिर्फ़ अनुवाद नहीं: हर स्क्रीन हिंदी के लिए भी बनी है।' } },
    { title: { en: 'Budget Android phones', hi: 'सस्ते Android फ़ोन' }, text: { en: 'Runs on Android 8 and newer, and on any phone browser.', hi: 'Android 8 और नए पर, और किसी भी फ़ोन ब्राउज़र पर चलता है।' } },
    { title: { en: 'Patchy networks', hi: 'कमज़ोर नेटवर्क' }, text: { en: 'A workout logged without network is kept on the phone and sent when it is back.', hi: 'बिना नेटवर्क के लॉग किया वर्कआउट फ़ोन पर रहता है और नेटवर्क आते ही चला जाता है।' } },
    { title: { en: 'Phone first', hi: 'फ़ोन पहले' }, text: { en: 'Owners and staff run everything from a phone; a laptop is optional.', hi: 'मालिक और स्टाफ़ सब कुछ फ़ोन से चलाते हैं; लैपटॉप ज़रूरी नहीं।' } },
  ],
};

export const trust = {
  title: { en: 'Your data stays safe, and yours', hi: 'आपका डेटा सुरक्षित, और आपका' },
  sub: { en: 'In plain words, what we do with your gym’s data.', hi: 'सीधी भाषा में, हम आपके जिम के डेटा के साथ क्या करते हैं।' },
  items: [
    { en: 'Each gym’s data is kept apart from every other gym.', hi: 'हर जिम का डेटा दूसरे हर जिम से अलग रखा जाता है।' },
    { en: 'All connections are encrypted (HTTPS).', hi: 'सारे कनेक्शन एन्क्रिप्टेड (HTTPS) हैं।' },
    { en: 'Daily backups.', hi: 'रोज़ बैकअप।' },
    { en: 'You can download all your gym’s data at any time.', hi: 'आप कभी भी अपने जिम का पूरा डेटा डाउनलोड कर सकते हैं।' },
    { en: 'Members can download their data or ask to delete it.', hi: 'मेंबर अपना डेटा डाउनलोड कर सकते हैं या हटाने को कह सकते हैं।' },
    { en: 'We never sell your data.', hi: 'हम आपका डेटा कभी नहीं बेचते।' },
    { en: 'Made in India, support in Hindi and English.', hi: 'भारत में बना, हिंदी और इंग्लिश में सहायता।' },
  ] as L[],
};

export const fit = {
  title: { en: 'Is SYNO right for you?', hi: 'क्या SYNO आपके लिए सही है?' },
  sub: { en: 'SYNO fits best if most of these are true.', hi: 'SYNO सबसे अच्छा तब है जब इनमें से ज़्यादातर बातें सही हों।' },
  items: [
    { en: 'You run one gym or several branches', hi: 'आपका एक जिम है या कई ब्रांच' },
    { en: 'You have roughly 50 to 2,000 members', hi: 'आपके लगभग 50 से 2,000 मेंबर हैं' },
    { en: 'Your staff use ordinary Android phones', hi: 'आपका स्टाफ़ आम Android फ़ोन चलाता है' },
    { en: 'You take payments by UPI, cash or card', hi: 'आप UPI, कैश या कार्ड से पेमेंट लेते हैं' },
    { en: 'You want members to stay longer and renew on time', hi: 'आप चाहते हैं कि मेंबर लंबे टिकें और समय पर रिन्यू करें' },
  ] as L[],
};

export const steps = {
  title: { en: 'How getting started works', hi: 'शुरुआत कैसे होती है' },
  items: [
    { title: { en: 'A free demo', hi: 'फ़्री डेमो' }, text: { en: 'We show SYNO on your phone, with your gym’s plans.', hi: 'हम आपके जिम के प्लान के साथ आपके फ़ोन पर SYNO दिखाते हैं।' } },
    { title: { en: 'Set up in a day', hi: 'एक दिन में सेटअप' }, text: { en: 'Add branches and plans, import members from Excel, print the QR poster.', hi: 'ब्रांच और प्लान जोड़ें, Excel से मेंबर लाएँ, QR पोस्टर प्रिंट करें।' } },
    { title: { en: 'Members join', hi: 'मेंबर जुड़ते हैं' }, text: { en: 'They scan the QR, you approve, and the gym runs from the app.', hi: 'वे QR स्कैन करते हैं, आप मंज़ूर करते हैं, और जिम ऐप से चलता है।' } },
  ],
};

export const faq: { q: L; a: L }[] = [
  {
    q: { en: 'Do my members need to download an app?', hi: 'क्या मेंबर को ऐप डाउनलोड करना ज़रूरी है?' },
    a: { en: 'They can install the Android app or open the web app and add it to their home screen. Both work the same.', hi: 'वे Android ऐप इंस्टॉल कर सकते हैं या वेब ऐप खोलकर होम स्क्रीन पर जोड़ सकते हैं। दोनों एक जैसे चलते हैं।' },
  },
  {
    q: { en: 'Can I bring my existing members?', hi: 'क्या पुराने मेंबर ला सकते हैं?' },
    a: { en: 'Yes. Upload your Excel sheet; SYNO checks it first and shows any rows to fix.', hi: 'हाँ। अपनी Excel शीट अपलोड करें; SYNO पहले जाँचता है और सुधारने वाली पंक्तियाँ दिखाता है।' },
  },
  {
    q: { en: 'I have more than one branch. Does it work?', hi: 'मेरी एक से ज़्यादा ब्रांच हैं। चलेगा?' },
    a: { en: 'Yes. Each branch has its own admins, QR and numbers, and you see all of them together.', hi: 'हाँ। हर ब्रांच के अपने एडमिन, QR और हिसाब होते हैं, और आप सब एक साथ देखते हैं।' },
  },
  {
    q: { en: 'Do I need a computer?', hi: 'क्या कंप्यूटर चाहिए?' },
    a: { en: 'No. Everything works on a phone. A laptop is handy for reports, not required.', hi: 'नहीं। सब कुछ फ़ोन पर चलता है। रिपोर्ट के लिए लैपटॉप काम का है, ज़रूरी नहीं।' },
  },
  {
    q: { en: 'What if the internet is slow?', hi: 'इंटरनेट धीमा हो तो?' },
    a: { en: 'SYNO is built for mobile data. Members can log a workout without network; it is sent when the phone is back online.', hi: 'SYNO मोबाइल डेटा के लिए बना है। मेंबर बिना नेटवर्क के वर्कआउट लॉग कर सकते हैं; नेटवर्क आते ही चला जाता है।' },
  },
];

export const ui: Record<string, L> = {
  featuresTitle: { en: 'Everything your gym runs on', hi: 'आपका जिम जिस पर चलता है, सब कुछ' },
  featuresSub: { en: 'Each part solves a problem you already have.', hi: 'हर हिस्सा आपकी किसी मौजूदा परेशानी को हल करता है।' },
  problem: { en: 'The problem', hi: 'परेशानी' },
  what: { en: 'What SYNO does', hi: 'SYNO क्या करता है' },
  outcome: { en: 'The outcome', hi: 'नतीजा' },
  desktop: { en: 'Laptop', hi: 'लैपटॉप' },
  mobile: { en: 'Phone', hi: 'फ़ोन' },
  pricingTitle: { en: 'Pricing', hi: 'कीमत' },
  testimonialsTitle: { en: 'From gym owners', hi: 'जिम मालिकों की बात' },
  faqTitle: { en: 'Questions owners ask', hi: 'मालिक जो पूछते हैं' },
  contactTitle: { en: 'See SYNO on your own phone', hi: 'SYNO अपने फ़ोन पर देखें' },
  contactSub: { en: 'A free demo, in Hindi or English, with your gym’s plans.', hi: 'आपके जिम के प्लान के साथ, हिंदी या इंग्लिश में फ़्री डेमो।' },
  whatsapp: { en: 'WhatsApp', hi: 'WhatsApp' },
  call: { en: 'Call', hi: 'कॉल' },
  email: { en: 'Email', hi: 'ईमेल' },
  close: { en: 'Close', hi: 'बंद करें' },
  enlarge: { en: 'Open larger', hi: 'बड़ा देखें' },
  comingSoon: { en: 'Screenshot coming soon', hi: 'स्क्रीनशॉट जल्द' },
  language: { en: 'हिंदी', hi: 'English' },
  languageLabel: { en: 'Read this page in Hindi', hi: 'यह पेज इंग्लिश में पढ़ें' },
  theme: { en: 'Dark mode', hi: 'डार्क मोड' },
  privacy: { en: 'Privacy', hi: 'प्राइवेसी' },
  terms: { en: 'Terms', hi: 'शर्तें' },
  footer: { en: 'Gym management, made in India.', hi: 'जिम मैनेजमेंट, भारत में बना।' },
  skip: { en: 'Skip to content', hi: 'सामग्री पर जाएँ' },
};
