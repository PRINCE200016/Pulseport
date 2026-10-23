import { useTranslation } from 'react-i18next';
import type { Schemas } from '../../api/http';
import './fitplan.css';

type Workout = Schemas['WorkoutContent'];
type Diet = Schemas['DietContent'];

/** "4 × 8-10 · 90 s rest" for an exercise. */
const exerciseMeta = (t: (key: string, options?: Record<string, unknown>) => string, e: Schemas['WorkoutExercise']) =>
  [t('fitplan.setsReps', { sets: e.sets, reps: e.reps }), e.restSeconds ? t('fitplan.rest', { count: e.restSeconds }) : null].filter(Boolean).join(' · ');

/** Workout days (M7.7). todayDay marks and opens today's day; other days fold. */
export const WorkoutView = ({ workout, todayDay }: { workout?: Workout; todayDay?: number | null }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-fitplan">
      {(workout?.days ?? []).map((day, index) => (
        <details key={index} className="pp-fitplan__day pp-surface" open={todayDay == null ? index === 0 : index === todayDay}>
          <summary className="pp-fitplan__summary">
            <span className="pp-fitplan__day-name">
              {t('fitplan.dayN', { n: index + 1 })} · {day.name}
            </span>
            {index === todayDay && <span className="pp-fitplan__today">{t('fitplan.today')}</span>}
          </summary>
          <ol className="pp-fitplan__list">
            {(day.exercises ?? []).map((e, i) => (
              <li key={i} className="pp-fitplan__item">
                <span className="pp-fitplan__name">{e.name}</span>
                <span className="pp-fitplan__meta">{exerciseMeta(t, e)}</span>
                {e.note && <span className="pp-fitplan__note">{e.note}</span>}
              </li>
            ))}
          </ol>
        </details>
      ))}
    </div>
  );
};

/** Diet meals in order, each with its items (M7.7). */
export const DietView = ({ diet }: { diet?: Diet }) => (
  <div className="pp-fitplan">
    {(diet?.meals ?? []).map((meal, index) => (
      <section key={index} className="pp-fitplan__day pp-surface" aria-label={meal.name}>
        <div className="pp-fitplan__summary">
          <span className="pp-fitplan__day-name">{meal.name}</span>
          {meal.time && <span className="pp-fitplan__meta pp-stat">{meal.time}</span>}
        </div>
        <ul className="pp-fitplan__list pp-fitplan__list--plain">
          {(meal.items ?? []).map((item, i) => (
            <li key={i} className="pp-fitplan__item">
              <span className="pp-fitplan__name">{item}</span>
            </li>
          ))}
        </ul>
        {meal.note && <p className="pp-fitplan__note">{meal.note}</p>}
      </section>
    ))}
  </div>
);
