import { useCallback, useEffect, useState } from 'react';
import { listSkills } from '../api/skillsApi';
import {
  getMyProfile,
  getMySkills,
  removeMySkill,
  updateMyProfile,
  upsertMySkill,
} from '../api/studentApi';
import ErrorState from '../components/ErrorState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import ProfileDetailsCard from '../components/ProfileDetailsCard';
import SkillsManagerSection from '../components/SkillsManagerSection';
import { useAuth } from '../context/AuthContext';

export default function ProfilePage() {
  const { syncUserProfile } = useAuth();

  const [profile, setProfile] = useState(null);
  const [skills, setSkills] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);

  const [catalog, setCatalog] = useState([]);
  const [catalogLoading, setCatalogLoading] = useState(true);
  const [catalogError, setCatalogError] = useState(null);

  const loadCatalog = useCallback(async () => {
    setCatalogLoading(true);
    setCatalogError(null);
    try {
      const items = await listSkills();
      setCatalog(Array.isArray(items) ? items : []);
    } catch (error) {
      setCatalogError(error?.message || 'Unable to load skills catalog.');
    } finally {
      setCatalogLoading(false);
    }
  }, []);

  const loadProfileAndSkills = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const [profileData, skillsData] = await Promise.all([getMyProfile(), getMySkills()]);
      setProfile(profileData);
      setSkills(Array.isArray(skillsData) ? skillsData : []);
    } catch (error) {
      setLoadError(error?.message || 'Unable to load your profile right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfileAndSkills();
    loadCatalog();
  }, [loadProfileAndSkills, loadCatalog]);

  async function handleSaveProfile(payload) {
    const updated = await updateMyProfile(payload);
    setProfile(updated);
    syncUserProfile(updated);
    return updated;
  }

  async function handleUpsertSkill(payload) {
    const saved = await upsertMySkill(payload);
    setSkills((prev) => {
      const index = prev.findIndex((item) => item.skillId === saved.skillId);
      if (index >= 0) {
        const next = [...prev];
        next[index] = saved;
        return next;
      }
      return [...prev, saved];
    });
    return saved;
  }

  async function handleRemoveSkill(skillId) {
    await removeMySkill(skillId);
    setSkills((prev) => prev.filter((item) => item.skillId !== skillId));
  }

  if (loading) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">My Profile</h1>
            <p className="sb-page-description">
              Loading your profile information and verified skills...
            </p>
          </div>
        </div>
        <LoadingSkeleton label="Loading profile and skills" />
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">My Profile</h1>
            <p className="sb-page-description">
              Manage your personal profile details and skill proficiencies.
            </p>
          </div>
        </div>
        <ErrorState
          title="Unable to load profile"
          message={loadError}
          onRetry={() => {
            loadProfileAndSkills();
            loadCatalog();
          }}
        />
      </div>
    );
  }

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">My Profile</h1>
          <p className="sb-page-description">
            Manage your academic details, availability, and portfolio skills.
          </p>
        </div>
      </div>

      <div className="sb-profile-layout">
        <ProfileDetailsCard profile={profile} onSave={handleSaveProfile} />
        <SkillsManagerSection
          skills={skills}
          catalog={catalog}
          catalogLoading={catalogLoading}
          catalogError={catalogError}
          onRetryCatalog={loadCatalog}
          onUpsertSkill={handleUpsertSkill}
          onRemoveSkill={handleRemoveSkill}
        />
      </div>
    </div>
  );
}
