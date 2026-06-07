import './stimulus_bootstrap.js';
import './bootstrap.js';
import './styles/app.css';
import { Chart } from 'chart.js';
import Annotation from 'chartjs-plugin-annotation';

Chart.register(Annotation);

document.addEventListener('chartjs:pre-connect', ({ target }) => {
    const existing = Chart.getChart(target);
    if (existing) existing.destroy();
});

