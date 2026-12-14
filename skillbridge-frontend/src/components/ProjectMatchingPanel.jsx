import { useCallback, useEffect, useState } from 'react';
import {
  cancelInvitation,
  getProjectInvitations,
  sendBatchInvitations,
  sendInvitation,
} from '../api/invitationsApi';
import {
  getTeamRecommendations,
  getTeamSkillGaps,
  rankCandidates,
} from '../api/matchingApi';
import CandidateRankingTab from './CandidateRankingTab';
import ProjectInvitationsTab from './ProjectInvitationsTab';
import SkillGapTab from './SkillGapTab';
import TeamRecommendationTab from './TeamRecommendationTab';

const TABS = [
  { id: 'candidates', label: 'Candidate Ranking' },
  { id: 'recommendations', label: 'Team Recommendations' },
  { id: 'gaps', label: 'Skill-Gap Analysis' },
  { id: 'invitations', label: 'Project Invitations' },
];

export default function ProjectMatchingPanel({ project, projectVersion }) {
  const [activeTab, setActiveTab] = useState('candidates');

  // Candidate Ranking state
  const [includeMembers, setIncludeMembers] = useState(true);
  const [candidates, setCandidates] = useState(null);
  const [candidatesLoading, setCandidatesLoading] = useState(false);
  const [candidatesError, setCandidatesError] = useState(null);

  // Team Recommendations state
  const [recommendation, setRecommendation] = useState(null);
  const [recLoading, setRecLoading] = useState(false);
  const [recError, setRecError] = useState(null);

  // Skill-Gap Analysis state
  const [gapReport, setGapReport] = useState(null);
  const [gapsLoading, setGapsLoading] = useState(false);
  const [gapsError, setGapsError] = useState(null);

  // Project Invitations state (owner-only overview & status badges)
  const [projectInvitations, setProjectInvitations] = useState(null);
  const [invLoading, setInvLoading] = useState(false);
  const [invError, setInvError] = useState(null);

  const loadProjectInvitations = useCallback(async () => {
    setInvLoading(true);
    setInvError(null);
    try {
      const items = await getProjectInvitations(project.id);
      setProjectInvitations(Array.isArray(items) ? items : []);
    } catch (err) {
      setInvError(err?.message || 'Unable to load project invitations.');
    } finally {
      setInvLoading(false);
    }
  }, [project.id]);

  const loadCandidates = useCallback(
    async (withMembers) => {
      setCandidatesLoading(true);
      setCandidatesError(null);
      try {
        const result = await rankCandidates(project.id, { includeMembers: withMembers });
        setCandidates(Array.isArray(result) ? result : []);
      } catch (err) {
        setCandidatesError(err?.message || 'Unable to load ranked candidates.');
      } finally {
        setCandidatesLoading(false);
      }
    },
    [project.id]
  );

  const loadRecommendations = useCallback(async () => {
    setRecLoading(true);
    setRecError(null);
    try {
      const result = await getTeamRecommendations(project.id);
      setRecommendation(result);
    } catch (err) {
      setRecError(err?.message || 'Unable to generate team recommendations.');
    } finally {
      setRecLoading(false);
    }
  }, [project.id]);

  const loadGaps = useCallback(async () => {
    setGapsLoading(true);
    setGapsError(null);
    try {
      const result = await getTeamSkillGaps(project.id);
      setGapReport(result);
    } catch (err) {
      setGapsError(err?.message || 'Unable to analyze team skill gaps.');
    } finally {
      setGapsLoading(false);
    }
  }, [project.id]);

  // Clear cached snapshots whenever project details or requirements change
  useEffect(() => {
    setCandidates(null);
    setCandidatesError(null);
    setRecommendation(null);
    setRecError(null);
    setGapReport(null);
    setGapsError(null);
    setProjectInvitations(null);
    setInvError(null);
  }, [project.id, projectVersion]);

  useEffect(() => {
    if (projectInvitations === null && !invLoading && !invError) {
      loadProjectInvitations();
    }
  }, [projectInvitations, invLoading, invError, loadProjectInvitations]);

  useEffect(() => {
    if (activeTab === 'candidates' && candidates === null && !candidatesLoading && !candidatesError) {
      loadCandidates(includeMembers);
    } else if (
      activeTab === 'recommendations' &&
      recommendation === null &&
      !recLoading &&
      !recError
    ) {
      loadRecommendations();
    } else if (activeTab === 'gaps' && gapReport === null && !gapsLoading && !gapsError) {
      loadGaps();
    }
  }, [
    activeTab,
    candidates,
    candidatesLoading,
    candidatesError,
    recommendation,
    recLoading,
    recError,
    gapReport,
    gapsLoading,
    gapsError,
    includeMembers,
    loadCandidates,
    loadRecommendations,
    loadGaps,
  ]);

  function handleToggleIncludeMembers(nextValue) {
    setIncludeMembers(nextValue);
    loadCandidates(nextValue);
  }

  async function handleSendInvitation({ recipientId, proposedRole, message }) {
    const created = await sendInvitation({
      projectId: project.id,
      recipientId,
      proposedRole,
      message,
    });
    await loadProjectInvitations();
    return created;
  }

  async function handleSendBatchInvitations(recipients) {
    const result = await sendBatchInvitations({
      projectId: project.id,
      recipients,
    });
    await loadProjectInvitations();
    return result;
  }

  async function handleCancelProjectInvitation(invitationId) {
    await cancelInvitation(invitationId);
    await loadProjectInvitations();
  }

  return (
    <section className="sb-card sb-panel" aria-label="Matching and team recommendations">
      <div className="sb-panel-header">
        <div>
          <h2 className="sb-section-title">Matching, Recommendations & Invitations</h2>
          <p className="sb-section-subtitle">
            Owner-only candidate scoring, greedy team recommendations, skill-gap analysis, and team invitations.
          </p>
        </div>
      </div>

      <div className="sb-tablist" role="tablist" aria-label="Matching analysis views">
        {TABS.map((tab) => {
          const isSelected = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={isSelected}
              className={`sb-tab-btn ${isSelected ? 'sb-tab-btn-active' : ''}`}
              onClick={() => setActiveTab(tab.id)}
            >
              {tab.label}
            </button>
          );
        })}
      </div>

      {activeTab === 'candidates' && (
        <CandidateRankingTab
          candidates={candidates}
          project={project}
          projectInvitations={projectInvitations || []}
          loading={candidatesLoading}
          error={candidatesError}
          includeMembers={includeMembers}
          onToggleIncludeMembers={handleToggleIncludeMembers}
          onRefresh={() => {
            loadCandidates(includeMembers);
            loadProjectInvitations();
          }}
          onSendInvitation={handleSendInvitation}
          onSendBatchInvitations={handleSendBatchInvitations}
        />
      )}

      {activeTab === 'recommendations' && (
        <TeamRecommendationTab
          recommendation={recommendation}
          existingMembers={project.members}
          loading={recLoading}
          error={recError}
          onRefresh={loadRecommendations}
        />
      )}

      {activeTab === 'gaps' && (
        <SkillGapTab
          gapReport={gapReport}
          projectRequirements={project.requirements}
          loading={gapsLoading}
          error={gapsError}
          onRefresh={loadGaps}
        />
      )}

      {activeTab === 'invitations' && (
        <ProjectInvitationsTab
          invitations={projectInvitations || []}
          loading={invLoading}
          error={invError}
          onRefresh={loadProjectInvitations}
          onCancelInvitation={handleCancelProjectInvitation}
        />
      )}
    </section>
  );
}
