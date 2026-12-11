# Rakho

অ্যান্ড্রয়েড ভিডিও এডিটরের ২৪টি স্ক্রিন ও একটি অফলাইন ডিজাইন ডেমো। Rakho একটি প্রস্তাবিত নাম। ছবিতে দেখানো সময়, ফাইলের আকার ও দাম ডেমোর উদাহরণ।

## কোথা থেকে শুরু করবেন

- [ডেমো](Rakho.html) ব্রাউজারে খুলুন। স্ক্রিন বাছাইয়ের মেনু, তীরচিহ্ন বা মূল বাটনগুলো ব্যবহার করুন। কম্পিউটারে প্রতিটি স্ক্রিনের পাশে বাংলায় ব্যাখ্যা আছে।
- সরাসরি [১৬ নম্বর স্ক্রিনে](Rakho.html#16) গিয়ে **Preview fix** চাপুন। মাঝের দাগ টেনে তুলনার ভঙ্গিটি দেখুন। **Use copy & resume** চাপলে ডেমোটি সেভ হওয়ার স্ক্রিনে যাবে। প্রিভিউর দুই পাশেই একই নমুনা ছবি রয়েছে।
- [২৪টি স্ক্রিন একসঙ্গে](All-24-screens.png), [মূল তিনটি স্ক্রিন](Overview.png) ও [এক্সপোর্টের চার ধাপ](Export-Rescue.png) দেখুন। আলাদা ছবিগুলো [Screens](Screens) ফোল্ডারে ১২৩৬ × ২৬৭৬ পিক্সেলে আছে। [Boards](Boards) ফোল্ডারে প্রতি ছবিতে চারটি করে স্ক্রিন আছে।
- [বাংলা গবেষণা প্রতিবেদন](Research-BN.html) এবং [মার্কডাউন কপি](Research-BN.md) থেকে প্লে স্টোরের লিংক, প্রাথমিক ফিচার ও পরীক্ষার প্রস্তাব পাওয়া যাবে।

এই ডেমোতে ভিডিও এডিট, ফাইল নির্বাচন, শেয়ার বা রেন্ডার হয় না। সব নিয়ন্ত্রণ ইন্টার‌্যাকটিভ নয়। একই প্রজেক্টের একাধিক অবস্থা আলাদাভাবে দেখানো হয়েছে। ২০ নম্বর স্ক্রিনে এক্সপোর্ট থেমে থাকা অবস্থার উদাহরণ আছে।

## Design source

The screens use a 412 × 892 layout with Manrope, Noto Sans Bengali and Lucide icons. The design uses a dark charcoal canvas, lime for primary actions and saved progress, lavender for caption tracks and peach for issues. The source folder contains the artwork, font and icon licenses, built-in ImageGen prompts, CSS and Node scripts. The travel frames are fictional.

The HTML files work offline without installing anything. To rebuild the images from the source, use Node 24 with the lucide, sharp, playwright, jszip and marked packages and a locally installed Microsoft Edge browser. From the Source directory, run `node render.cjs png boards` and then `node pack.cjs`. This regenerates this design folder and its sibling ZIP. The code is for design rendering only.
