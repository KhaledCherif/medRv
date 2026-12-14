/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./src/**/*.{html,ts}'],
  theme: {
    extend: {
      colors: { navy: '#073b6f', 'navy-deep': '#062d56', teal: '#08b9b4', 'teal-dark': '#009b9a', 'teal-ink': '#007a78', mist: '#eef8fc' },
      boxShadow: { soft: '0 14px 40px rgba(7, 59, 111, 0.12)' }
    }
  },
  plugins: []
};
